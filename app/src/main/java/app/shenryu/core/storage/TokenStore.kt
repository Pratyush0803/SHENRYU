package app.shenryu.core.storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.shenryu.core.network.NetworkDefaults
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.tokenDataStore: DataStore<Preferences> by preferencesDataStore(name = "shenryu_tokens")

@Serializable
data class MalTokenData(
    @SerialName("token_type") val tokenType: String = "Bearer",
    @SerialName("expires_in") val expiresIn: Long = 0L,
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("refresh_token") val refreshToken: String = "",
    val savedAtMs: Long = System.currentTimeMillis(),
) {
    fun valid() = accessToken.isNotBlank() && refreshToken.isNotBlank() && expiresIn > 0
    val expiresAtMs: Long get() = savedAtMs + (expiresIn * 1000L)
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs >= expiresAtMs - 60_000L
}

private object KeystoreTokenCrypto {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "shenryu_token_aes_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH = 12
    private const val TAG_BITS = 128

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return "enc1:" + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decrypt(stored: String): String? {
        if (!stored.startsWith("enc1:")) return stored
        return runCatching {
            val raw = Base64.decode(stored.removePrefix("enc1:"), Base64.NO_WRAP)
            if (raw.size <= IV_LENGTH) return@runCatching null
            val iv = raw.copyOfRange(0, IV_LENGTH)
            val ciphertext = raw.copyOfRange(IV_LENGTH, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }
}

/**
 * Persists user OAuth tokens encrypted at rest via Android Keystore (AES-256-GCM) inside
 * private app DataStore Preferences.
 */
class TokenStore(
    private val context: Context,
    private val json: Json = NetworkDefaults.json,
) {
    private val anilistKey = stringPreferencesKey("anilist_token")
    private val malKey = stringPreferencesKey("mal_token")
    private val malChallengeKey = stringPreferencesKey("mal_code_challenge")
    val sessionLock = kotlinx.coroutines.sync.Mutex()
    private val aniOwner = androidx.datastore.preferences.core.intPreferencesKey("anilist_owner")
    private val malOwner = androidx.datastore.preferences.core.intPreferencesKey("mal_owner")

    suspend fun owner(mal: Boolean): Int? = context.tokenDataStore.data.first()[if (mal) malOwner else aniOwner]

    suspend fun bindOwner(mal: Boolean, id: Int) {
        context.tokenDataStore.edit { it[if (mal) malOwner else aniOwner] = id }
    }

    private val discordKey = stringPreferencesKey("discord_token")

    val anilistTokenFlow: Flow<String?> = context.tokenDataStore.data.map { prefs ->
        prefs[anilistKey]?.let { KeystoreTokenCrypto.decrypt(it) }
    }
    val malTokenFlow: Flow<MalTokenData?> = context.tokenDataStore.data.map { prefs ->
        val decrypted = prefs[malKey]?.let { KeystoreTokenCrypto.decrypt(it) } ?: return@map null
        runCatching { json.decodeFromString<MalTokenData>(decrypted) }.getOrNull()
    }

    suspend fun getAnilistToken(): String? = anilistTokenFlow.first()
    suspend fun saveAnilistToken(token: String, owner: Int) {
        context.tokenDataStore.edit {
            it[anilistKey] = KeystoreTokenCrypto.encrypt(token)
            it[aniOwner] = owner
        }
    }

    suspend fun clearAnilistToken() {
        context.tokenDataStore.edit {
            it.remove(anilistKey)
            it.remove(aniOwner)
        }
    }

    suspend fun getMalToken(): MalTokenData? = malTokenFlow.first()
    suspend fun saveMalToken(token: MalTokenData, owner: Int? = null, previous: MalTokenData? = null): Boolean {
        if (!token.valid()) return false
        var saved = false
        val raw = json.encodeToString(token.copy(savedAtMs = System.currentTimeMillis()))
        context.tokenDataStore.edit {
            if (previous != null) {
                val current = it[malKey]?.let(KeystoreTokenCrypto::decrypt) ?: return@edit
                if (json.decodeFromString<MalTokenData>(current) != previous) return@edit
            }
            it[malKey] = KeystoreTokenCrypto.encrypt(raw)
            if (owner != null) {
                it[malOwner] = owner
                it.remove(malChallengeKey)
            }
            saved = true
        }
        return saved
    }

    suspend fun clearMalToken() {
        context.tokenDataStore.edit {
            it.remove(malKey)
            it.remove(malOwner)
            it.remove(malChallengeKey)
        }
    }

    suspend fun saveMalCodeChallenge(challenge: String) {
        context.tokenDataStore.edit { it[malChallengeKey] = KeystoreTokenCrypto.encrypt(challenge) }
    }

    suspend fun getMalCodeChallenge(): String? =
        context.tokenDataStore.data.map { prefs ->
            prefs[malChallengeKey]?.let { KeystoreTokenCrypto.decrypt(it) }
        }.first()

    suspend fun clearDiscordToken() {
        context.tokenDataStore.edit { it.remove(discordKey) }
    }
}
