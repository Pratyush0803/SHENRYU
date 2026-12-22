package app.shenryu.data.backup

import java.io.InputStream

import android.content.Context
import android.net.Uri
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.protobuf.ProtoBuf
import kotlinx.serialization.protobuf.ProtoNumber
import okio.buffer
import okio.gzip
import okio.source
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException

@OptIn(ExperimentalSerializationApi::class)
class BackupDecoder(
    private val context: Context? = null,
    private val protoBuf: ProtoBuf = ProtoBuf { encodeDefaults = false },
) {
    fun readBytes(uri: Uri): ByteArray {
        val resolver = context?.contentResolver
            ?: throw IOException("Unable to access storage resolver")
        return resolver.openInputStream(uri)?.use { readBounded(it, MAX_RAW) }
            ?: throw IOException("Unable to open backup file")
    }

    fun decode(uri: Uri): BackupArchive {
        return decodeBytes(readBytes(uri))
    }

    fun decodeFile(file: File): BackupArchive {
        if (!file.exists()) {
            throw IOException("Staged backup file not found")
        }
        return decodeBytes(file.inputStream().use { readBounded(it, MAX_RAW) })
    }

    fun decodeBytes(rawBytes: ByteArray): BackupArchive {
        if (rawBytes.size > MAX_RAW) throw IOException("Backup exceeds 32 MiB")
        if (rawBytes.size < 2) {
            throw IOException("Backup file is empty or corrupted")
        }

        val payloadBytes = ByteArrayInputStream(rawBytes).source().buffer().use { buffered ->
            val id1id2 = buffered.peek().apply { require(2) }.readShort().toInt() and 0xFFFF
            when (id1id2) {
                GZIP_MAGIC -> buffered.gzip().buffer().use { readBounded(it.inputStream(), MAX_EXPANDED) }
                MAGIC_JSON_1, MAGIC_JSON_2, MAGIC_JSON_3 -> {
                    throw IOException("Unsupported JSON backup format")
                }
                else -> rawBytes
            }
        }

        return try {
            if (isLegacyBackup(payloadBytes)) {
                protoBuf.decodeFromByteArray(LegacyBackupArchive.serializer(), payloadBytes)
                    .toBackupArchive()
            } else {
                protoBuf.decodeFromByteArray(BackupArchive.serializer(), payloadBytes)
            }
        } catch (_: SerializationException) {
            throw IOException("Invalid or corrupted backup archive")
        }
    }

    internal fun isLegacyBackup(bytes: ByteArray): Boolean {
        return try {
            val probe = protoBuf.decodeFromByteArray(LegacyProbe.serializer(), bytes)
            probe.isLegacy && (probe.animeSources.isNotEmpty() || probe.legacyAnime.isNotEmpty())
        } catch (_: SerializationException) {
            false
        }
    }

    @Serializable
    private data class LegacyProbe(
        @ProtoNumber(3) val legacyAnime: List<BackupAnimeEntry> = emptyList(),
        @ProtoNumber(103) val animeSources: List<BackupSourceEntry> = emptyList(),
        @ProtoNumber(500) val isLegacy: Boolean = true,
    )

    companion object {
        private const val MAX_RAW = 32 * 1024 * 1024
        private const val MAX_EXPANDED = 64 * 1024 * 1024

        internal fun readBounded(input: InputStream, limit: Int): ByteArray {
            val output = okio.Buffer()
            val chunk = ByteArray(8192)
            while (true) {
                val count = input.read(chunk)
                if (count < 0) break
                if (output.size + count > limit) throw IOException("File exceeds ${limit / 1048576} MiB limit")
                output.write(chunk, 0, count)
            }
            return output.readByteArray()
        }

        private const val GZIP_MAGIC = 0x1F8B
        private const val MAGIC_JSON_1 = 0x7B7D // `{}`
        private const val MAGIC_JSON_2 = 0x7B22 // `{"`
        private const val MAGIC_JSON_3 = 0x7B0A // `{\n`
    }
}
