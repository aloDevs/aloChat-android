package alochat.core

import android.util.Base64
import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.modes.ChaCha20Poly1305
import org.bouncycastle.crypto.params.AEADParameters
import org.bouncycastle.crypto.params.Argon2Parameters
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import java.security.SecureRandom

/**
 * E2E for direct messages.
 * - Identity: X25519 key pair per account.
 * - Private key is stored on the server only wrapped: Argon2id(password | recovery code) -> ChaCha20-Poly1305.
 * - Conversation key: HKDF-SHA256(X25519(me, peer), info = "alochat-dm:<lowId>:<highId>").
 * - Each attachment is encrypted with its own random key, carried inside the encrypted message payload.
 */
object Crypto {
    private val rnd = SecureRandom()
    private const val NONCE = 12

    fun b64(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP)
    fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)

    fun random(n: Int) = ByteArray(n).also { rnd.nextBytes(it) }

    /** returns (private, public) */
    fun generateKeyPair(): Pair<ByteArray, ByteArray> {
        val priv = X25519PrivateKeyParameters(rnd)
        return priv.encoded to priv.generatePublicKey().encoded
    }

    fun publicFromPrivate(priv: ByteArray): ByteArray = X25519PrivateKeyParameters(priv, 0).generatePublicKey().encoded

    fun newRecoveryCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (0 until 20).map { alphabet[rnd.nextInt(alphabet.length)] }
            .chunked(4).joinToString("-") { it.joinToString("") }
    }

    fun normalizeCode(code: String) = code.uppercase().filter { it.isLetterOrDigit() }

    private fun argon(secret: String, salt: ByteArray): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withSalt(salt)
            .withIterations(2)
            .withMemoryAsKB(32 * 1024)
            .withParallelism(1)
            .build()
        val gen = Argon2BytesGenerator().apply { init(params) }
        return ByteArray(32).also { gen.generateBytes(secret.toByteArray(Charsets.UTF_8), it) }
    }

    fun seal(key: ByteArray, plain: ByteArray): ByteArray {
        val nonce = random(NONCE)
        val c = ChaCha20Poly1305().apply { init(true, AEADParameters(KeyParameter(key), 128, nonce)) }
        val out = ByteArray(c.getOutputSize(plain.size))
        val n = c.processBytes(plain, 0, plain.size, out, 0)
        c.doFinal(out, n)
        return nonce + out
    }

    fun open(key: ByteArray, data: ByteArray): ByteArray {
        val nonce = data.copyOfRange(0, NONCE)
        val c = ChaCha20Poly1305().apply { init(false, AEADParameters(KeyParameter(key), 128, nonce)) }
        val out = ByteArray(c.getOutputSize(data.size - NONCE))
        val n = c.processBytes(data, NONCE, data.size - NONCE, out, 0)
        c.doFinal(out, n)
        return out
    }

    fun wrapKey(priv: ByteArray, secret: String): String {
        val salt = random(16)
        return b64(salt + seal(argon(secret, salt), priv))
    }

    fun unwrapKey(blob: String, secret: String): ByteArray {
        val raw = unb64(blob)
        val salt = raw.copyOfRange(0, 16)
        return open(argon(secret, salt), raw.copyOfRange(16, raw.size))
    }

    fun conversationKey(myPriv: ByteArray, peerPub: String, a: Long, b: Long): ByteArray {
        require(unb64(peerPub).size == 32) { "bad public key" }
        val agreement = X25519Agreement().apply { init(X25519PrivateKeyParameters(myPriv, 0)) }
        val shared = ByteArray(agreement.agreementSize)
        agreement.calculateAgreement(X25519PublicKeyParameters(unb64(peerPub), 0), shared, 0)
        val (lo, hi) = if (a < b) a to b else b to a
        val hkdf = HKDFBytesGenerator(SHA256Digest())
        hkdf.init(HKDFParameters(shared, null, "alochat-dm:$lo:$hi".toByteArray()))
        return ByteArray(32).also { hkdf.generateBytes(it, 0, 32) }
    }

    fun encryptText(key: ByteArray, plain: String): String = b64(seal(key, plain.toByteArray(Charsets.UTF_8)))

    fun decryptText(key: ByteArray, body: String): String? = try {
        String(open(key, unb64(body)), Charsets.UTF_8)
    } catch (e: Exception) {
        android.util.Log.w("xdcrypto", "decrypt failed: ${e.javaClass.simpleName}: ${e.message}")
        null
    }

    /** True if [priv] belongs to [publicKey] (base64). */
    /** True if [s] is a base64 X25519 public key. */
    fun validKey(s: String?): Boolean = s != null && runCatching { unb64(s).size == 32 }.getOrDefault(false)

    fun matches(priv: ByteArray?, publicKey: String?): Boolean =
        priv != null && publicKey != null && runCatching { b64(publicFromPrivate(priv)) == publicKey }.getOrDefault(false)
}
