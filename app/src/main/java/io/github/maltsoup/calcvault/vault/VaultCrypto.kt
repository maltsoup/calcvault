package io.github.maltsoup.calcvault.vault

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.spec.MGF1ParameterSpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

/**
 * Key hierarchy for CalcVault:
 *
 *   PIN ──PBKDF2-HMAC-SHA256 (120k iters, 16-byte salt)──▶ KEK (AES-256)
 *   master key (random 256-bit) ──AES-256-GCM(KEK)──▶ PIN-wrapped blob
 *   PIN-wrapped blob ──RSA-OAEP-256 (Android Keystore, non-exportable)──▶ vault/pin.json
 *
 * Unlocking needs both the correct PIN and this device's Keystore key. A wrong PIN fails the
 * GCM tag check; the master key never touches disk unencrypted. Changing the PIN re-wraps the
 * same master key, so existing files remain readable. Losing the PIN (or the Keystore key)
 * means the vault cannot be recovered — there is no backdoor.
 *
 * Files are stored as: magic "CVF\x01" + 12-byte random IV + AES-256-GCM ciphertext + 128-bit tag.
 */
object VaultCrypto {

    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 8
    const val PBKDF2_ITERATIONS = 120_000

    private const val KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "calcvault_master_wrap_v1"
    private const val KEY_SIZE_BITS = 2048
    private const val PAYLOAD_MAGIC = 0x43565031 // "CVP1"
    private const val SALT_BYTES = 16
    private const val KEY_BYTES = 32
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128
    private const val STREAM_BUFFER = 64 * 1024
    private val MASTER_AAD = "calcvault:master:v1".toByteArray(Charsets.UTF_8)
    private val FILE_MAGIC = byteArrayOf('C'.code.toByte(), 'V'.code.toByte(), 'F'.code.toByte(), 1)

    private val random = SecureRandom()

    fun isValidPin(pin: String): Boolean =
        pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH &&
            pin[0] != '0' && // the calculator keypad never keeps a leading zero, so PINs can't have one
            pin.all { it in '0'..'9' }

    fun hasPin(context: Context): Boolean = pinFile(context).exists()

    /** Creates the PIN, generates a random master key and returns it unlocked. */
    fun createPin(context: Context, pin: String): ByteArray? {
        if (!isValidPin(pin) || hasPin(context)) return null
        val master = ByteArray(KEY_BYTES).also(random::nextBytes)
        return try {
            writePin(context, pin, master)
            master
        } catch (e: Exception) {
            wipe(master)
            Log.w(LOG_TAG, "Could not create PIN", e)
            null
        }
    }

    /** Returns the master key when [pin] is correct, otherwise null. */
    fun unlock(context: Context, pin: String): ByteArray? {
        if (!isValidPin(pin) || !hasPin(context)) return null
        val file = pinFile(context)
        return try {
            val stored = Base64.getDecoder().decode(JSONObject(file.readText()).getString("blob"))
            val payload = rsaCipher(Cipher.DECRYPT_MODE).doFinal(stored)
            val (iterations, salt, iv, ciphertext) = decodePayload(payload)
            val kek = deriveKek(pin, salt, iterations)
            try {
                val master = aesGcm(Cipher.DECRYPT_MODE, kek, iv).doFinal(ciphertext)
                if (master.size != KEY_BYTES) null else master
            } catch (e: Exception) {
                null // AEADBadTagException = wrong PIN
            } finally {
                wipe(kek)
            }
        } catch (e: Exception) {
            // Wrong PINs are handled above as AEADBadTagException. Anything reaching here is a
            // Keystore or data error; keep a local (logcat-only) trace to aid debugging.
            Log.w(LOG_TAG, "Could not unlock PIN payload", e)
            null
        }
    }

    /** Re-wraps the existing master key under a new PIN after verifying the current one. */
    fun changePin(context: Context, currentPin: String, newPin: String): Boolean {
        if (!isValidPin(newPin)) return false
        val master = unlock(context, currentPin) ?: return false
        return try {
            writePin(context, newPin, master)
            true
        } catch (e: Exception) {
            false
        } finally {
            wipe(master)
        }
    }

    private fun writePin(context: Context, pin: String, master: ByteArray) {
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        val kek = deriveKek(pin, salt, PBKDF2_ITERATIONS)
        val payload: ByteArray
        try {
            val ciphertext = aesGcm(Cipher.ENCRYPT_MODE, kek, iv).doFinal(master)
            payload = encodePayload(PBKDF2_ITERATIONS, salt, iv, ciphertext)
        } finally {
            wipe(kek)
        }
        val wrapped = rsaCipher(Cipher.ENCRYPT_MODE).doFinal(payload)
        val json = JSONObject()
            .put("v", 1)
            .put("blob", Base64.getEncoder().encodeToString(wrapped))
        val dir = vaultDir(context)
        if (!dir.exists()) dir.mkdirs()
        val target = pinFile(context)
        val tmp = File(dir, "pin.json.tmp")
        tmp.writeText(json.toString())
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.delete()
            throw IOException("Could not save PIN data")
        }
    }

    private fun pinFile(context: Context): File = File(vaultDir(context), "pin.json")

    fun vaultDir(context: Context): File = File(context.filesDir, "vault")

    /**
     * PBKDF2-HMAC-SHA256. The caller takes ownership of the returned 32-byte array and wipes
     * it after use — it must never be wiped here, because this is the same array that is
     * returned (zeroing it would silently turn every PIN's KEK into 32 zero bytes).
     */
    internal fun deriveKek(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, iterations, 256)
        try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            return factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encodePayload(iterations: Int, salt: ByteArray, iv: ByteArray, ct: ByteArray): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeInt(PAYLOAD_MAGIC)
            out.writeInt(iterations)
            out.writeInt(salt.size); out.write(salt)
            out.writeInt(iv.size); out.write(iv)
            out.writeInt(ct.size); out.write(ct)
        }
        return bytes.toByteArray()
    }

    private data class Payload(val iterations: Int, val salt: ByteArray, val iv: ByteArray, val ct: ByteArray)

    private fun decodePayload(bytes: ByteArray): Payload {
        DataInputStream(ByteArrayInputStream(bytes)).use { input ->
            if (input.readInt() != PAYLOAD_MAGIC) throw IOException("Bad PIN payload")
            val iterations = input.readInt()
            if (iterations !in 10_000..2_000_000) throw IOException("Bad iteration count")
            val salt = readChunk(input, 64)
            val iv = readChunk(input, 32)
            val ct = readChunk(input, 128)
            return Payload(iterations, salt, iv, ct)
        }
    }

    private fun readChunk(input: DataInputStream, max: Int): ByteArray {
        val size = input.readInt()
        if (size !in 1..max) throw IOException("Bad payload field")
        val data = ByteArray(size)
        input.readFully(data)
        return data
    }

    private fun loadKeyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun ensureRsaKey() {
        if (loadKeyStore().containsAlias(KEY_ALIAS)) return
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setKeySize(KEY_SIZE_BITS)
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
            .setRandomizedEncryptionRequired(true)
            .build()
        // AndroidKeyStore registers KeyGenerator only for AES/HMAC/DES; RSA keys must be
        // generated through KeyPairGenerator or the lookup throws NoSuchAlgorithmException.
        val generator = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, KEYSTORE)
        generator.initialize(spec)
        generator.generateKeyPair()
    }

    private fun rsaCipher(mode: Int): Cipher {
        if (mode == Cipher.ENCRYPT_MODE) ensureRsaKey()
        val ks = loadKeyStore()
        if (!ks.containsAlias(KEY_ALIAS)) throw IOException("Keystore key missing")
        val key: Key = if (mode == Cipher.ENCRYPT_MODE) {
            ks.getCertificate(KEY_ALIAS)?.publicKey ?: throw IOException("Keystore certificate missing")
        } else {
            ks.getKey(KEY_ALIAS, null) ?: throw IOException("Keystore private key missing")
        }
        // Android Keystore implements OAEP with SHA-256 but MGF1-SHA-1 unless told otherwise.
        // (The key is created with the default MGF1 digest, SHA-1, on every API level.)
        val spec = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)
        return Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding").apply {
            init(mode, key, spec)
        }
    }

    private fun aesGcm(mode: Int, key: ByteArray, iv: ByteArray): Cipher {
        if (key.size != KEY_BYTES) throw IOException("Bad key size")
        if (iv.size != IV_BYTES) throw IOException("Bad IV size")
        return Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_BITS, iv))
            updateAAD(MASTER_AAD)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // File / blob encryption
    // ---------------------------------------------------------------------------------------------

    /** Encrypts [input] into [output] (magic + IV + ciphertext + tag). Neither stream is closed. */
    fun encryptStream(input: InputStream, output: OutputStream, master: ByteArray) {
        val iv = ByteArray(IV_BYTES).also(random::nextBytes)
        output.write(FILE_MAGIC)
        output.write(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(master, "AES"), GCMParameterSpec(TAG_BITS, iv))
        val buffer = ByteArray(STREAM_BUFFER)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            val encrypted = cipher.update(buffer, 0, read) ?: continue
            if (encrypted.isNotEmpty()) output.write(encrypted)
        }
        output.write(cipher.doFinal())
        output.flush()
    }

    /**
     * Decrypts a blob from [input] into [output]. Neither stream is closed. Throws
     * AEADBadTagException (or IOException for malformed input) when the blob was modified.
     */
    fun decryptStream(input: InputStream, output: OutputStream, master: ByteArray) {
        val header = ByteArray(FILE_MAGIC.size + IV_BYTES)
        readFully(input, header)
        if (!header.copyOfRange(0, FILE_MAGIC.size).contentEquals(FILE_MAGIC)) {
            throw IOException("Unrecognised vault blob")
        }
        val iv = header.copyOfRange(FILE_MAGIC.size, header.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(master, "AES"), GCMParameterSpec(TAG_BITS, iv))
        val buffer = ByteArray(STREAM_BUFFER)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            val plain = cipher.update(buffer, 0, read) ?: continue
            if (plain.isNotEmpty()) output.write(plain)
        }
        val tail = cipher.doFinal() // verifies the GCM tag
        if (tail.isNotEmpty()) output.write(tail)
        output.flush()
    }

    fun encryptBytes(plain: ByteArray, master: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        encryptStream(ByteArrayInputStream(plain), out, master)
        return out.toByteArray()
    }

    fun decryptBytes(blob: ByteArray, master: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        decryptStream(ByteArrayInputStream(blob), out, master)
        return out.toByteArray()
    }

    private fun readFully(input: InputStream, target: ByteArray) {
        var offset = 0
        while (offset < target.size) {
            val read = input.read(target, offset, target.size - offset)
            if (read < 0) throw IOException("Truncated blob")
            offset += read
        }
    }

    fun wipe(bytes: ByteArray) = bytes.fill(0)

    private const val LOG_TAG = "CalcVault"
}
