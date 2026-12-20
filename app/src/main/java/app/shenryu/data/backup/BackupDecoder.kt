package app.shenryu.data.backup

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
        return resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("Unable to open backup file")
    }

    fun decode(uri: Uri): BackupArchive {
        return decodeBytes(readBytes(uri))
    }

    fun decodeFile(file: File): BackupArchive {
        if (!file.exists()) {
            throw IOException("Staged backup file not found")
        }
        return decodeBytes(file.readBytes())
    }

    fun decodeBytes(rawBytes: ByteArray): BackupArchive {
        if (rawBytes.size < 2) {
            throw IOException("Backup file is empty or corrupted")
        }

        val payloadBytes = ByteArrayInputStream(rawBytes).source().buffer().use { buffered ->
            val id1id2 = buffered.peek().apply { require(2) }.readShort().toInt() and 0xFFFF
            when (id1id2) {
                GZIP_MAGIC -> buffered.gzip().buffer().use { it.readByteArray() }
                MAGIC_JSON_1, MAGIC_JSON_2, MAGIC_JSON_3 -> {
                    throw IOException("Unsupported JSON backup format")
                }
                else -> buffered.readByteArray()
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
        private const val GZIP_MAGIC = 0x1F8B
        private const val MAGIC_JSON_1 = 0x7B7D // `{}`
        private const val MAGIC_JSON_2 = 0x7B22 // `{"`
        private const val MAGIC_JSON_3 = 0x7B0A // `{\n`
    }
}
