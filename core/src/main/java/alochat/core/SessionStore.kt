package alochat.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.dataStore by preferencesDataStore("session")

/** One signed-in account kept on this device. [priv] is the E2E private key wrapped by Android Keystore. */
@Serializable
data class StoredAccount(val id: Long, val token: String, val me: Me, val priv: String? = null)

/**
 * Up to [MAX] accounts per device; one is active. Token, profile and E2E key of the active account
 * are exposed directly; switching changes all three.
 */
class SessionStore(private val context: Context) {
    companion object {
        const val MAX = 10
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH = 128
    }

    private val secureRandom = SecureRandom()

    private val kAccounts = stringPreferencesKey("accounts")
    private val kActive = longPreferencesKey("active")
    private val listSer = ListSerializer(StoredAccount.serializer())

    private val _accounts = MutableStateFlow<List<StoredAccount>>(emptyList())
    val accounts: StateFlow<List<StoredAccount>> = _accounts.asStateFlow()
    private val _me = MutableStateFlow<Me?>(null)
    val me: StateFlow<Me?> = _me.asStateFlow()
    private val keys = HashMap<Long, ByteArray?>()

    @Volatile private var activeId: Long? = null

    val token: String? get() = active()?.token
    val privateKey: ByteArray? get() = activeId?.let { id -> keys.getOrPut(id) { active()?.priv?.let { runCatching { decrypt(Crypto.unb64(it)) }.getOrNull() } } }

    private fun active() = _accounts.value.firstOrNull { it.id == activeId }

    init {
        runBlocking {
            val p = context.dataStore.data.first()
            var list = p[kAccounts]?.let { runCatching { JsonX.decodeFromString(listSer, it) }.getOrNull() } ?: emptyList()
            var active = p[kActive]
            // migrate the single-account format
            val legacyToken = p[stringPreferencesKey("token")]
            val legacyMe = p[stringPreferencesKey("me")]?.let { runCatching { JsonX.decodeFromString(Me.serializer(), it) }.getOrNull() }
            if (list.isEmpty() && legacyToken != null && legacyMe != null) {
                list = listOf(StoredAccount(legacyMe.id, legacyToken, legacyMe, p[stringPreferencesKey("priv")]))
                active = legacyMe.id
            }
            _accounts.value = list
            activeId = active?.takeIf { id -> list.any { it.id == id } } ?: list.firstOrNull()?.id
            _me.value = active()?.me
        }
    }

    private suspend fun persist() {
        context.dataStore.edit {
            it.clear()
            it[kAccounts] = JsonX.encodeToString(listSer, _accounts.value)
            activeId?.let { id -> it[kActive] = id }
        }
    }

    private fun publish() {
        _me.value = active()?.me
    }

    /** Adds (or refreshes) an account and makes it active. */
    suspend fun signIn(token: String, me: Me, priv: ByteArray? = null) {
        val wrapped = priv?.let { Crypto.b64(encrypt(it)) }
        if (priv != null) keys[me.id] = priv
        val list = _accounts.value.toMutableList()
        val i = list.indexOfFirst { it.id == me.id }
        if (i >= 0) list[i] = list[i].copy(token = token, me = me, priv = wrapped ?: list[i].priv)
        else {
            if (list.size >= MAX) throw ApiException(0, "Up to $MAX accounts on one device")
            list.add(StoredAccount(me.id, token, me, wrapped))
        }
        _accounts.value = list
        activeId = me.id
        persist()
        publish()
    }

    suspend fun updateMe(me: Me) {
        val id = activeId ?: return
        if (me.id != id) return
        _accounts.value = _accounts.value.map { if (it.id == id) it.copy(me = me) else it }
        publish()
        persist()
    }

    suspend fun setPrivateKey(key: ByteArray) {
        val id = activeId ?: return
        keys[id] = key
        val wrapped = Crypto.b64(encrypt(key))
        _accounts.value = _accounts.value.map { if (it.id == id) it.copy(priv = wrapped) else it }
        persist()
    }

    suspend fun switchTo(id: Long) {
        if (_accounts.value.none { it.id == id }) return
        activeId = id
        persist()
        publish()
    }

    fun has(id: Long) = _accounts.value.any { it.id == id }

    /**
     * Removes one account (by id, so a late duplicate sign-out can't remove the account we switched to).
     * If it was the active one, the next signed-in account becomes active. Returns true if still signed in.
     */
    suspend fun remove(id: Long): Boolean {
        if (!has(id)) return activeId != null
        keys.remove(id)
        _accounts.value = _accounts.value.filter { it.id != id }
        if (activeId == id) activeId = _accounts.value.firstOrNull()?.id
        persist()
        publish()
        return activeId != null
    }

    // ---- Android Keystore wrapping ----
    private val alias = "alochat_master"

    private fun masterKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                // Reject callers that try to reuse an IV with this key.
                .setRandomizedEncryptionRequired(true)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun encrypt(data: ByteArray): ByteArray {
        // GCM requires a fresh nonce for every encryption under the same key.
        // Generate it explicitly instead of relying on provider defaults.
        val iv = ByteArray(GCM_IV_LENGTH).also(secureRandom::nextBytes)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, masterKey(), GCMParameterSpec(GCM_TAG_LENGTH, iv))
        }
        return iv + c.doFinal(data)
    }

    private fun decrypt(data: ByteArray): ByteArray {
        require(data.size > GCM_IV_LENGTH) { "Invalid encrypted session data" }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, masterKey(), GCMParameterSpec(GCM_TAG_LENGTH, data, 0, GCM_IV_LENGTH))
        return c.doFinal(data, GCM_IV_LENGTH, data.size - GCM_IV_LENGTH)
    }
}
