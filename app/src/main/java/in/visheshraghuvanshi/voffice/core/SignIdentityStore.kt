package `in`.visheshraghuvanshi.voffice.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Signing identities and their key custody.
 *
 * The private key never touches disk in the clear. It is encrypted with AES-256-GCM under a key that lives in the
 * Android Keystore (non-exportable, generated on first use), and the ciphertext is kept in app-private, no-backup
 * storage. If the user sets an identity password, the key is first encrypted under a PBKDF2-HMAC-SHA256 key derived
 * from that password, so signing needs the password even on an unlocked phone. The certificate is public and stored
 * in the clear next to the name/email it was issued to. Decryption happens in memory only, for the one signing call.
 */
object SignIdentityStore {
    private const val ALIAS = "voffice_sign_wrap"
    private const val FILE = "identities.json"

    /** A stored identity without its key. [certDer] is the public certificate. */
    class Stored(val id: String, val name: String, val email: String, val org: String, val created: Long,
                 val certDer: ByteArray, val passwordProtected: Boolean)

    private fun file(ctx: Context) = File(File(ctx.noBackupFilesDir, "signing").apply { mkdirs() }, FILE)

    private fun readAll(ctx: Context): JSONArray =
        runCatching { JSONArray(file(ctx).readText()) }.getOrDefault(JSONArray())

    private fun writeAll(ctx: Context, all: JSONArray) {
        val f = file(ctx)
        val part = File(f.path + ".part")
        part.writeText(all.toString())
        part.renameTo(f)
    }

    fun list(ctx: Context): List<Stored> {
        val all = readAll(ctx)
        return (0 until all.length()).mapNotNull { i ->
            val o = all.optJSONObject(i) ?: return@mapNotNull null
            Stored(o.optString("id"), o.optString("name"), o.optString("email"), o.optString("org"),
                o.optLong("created"), Base64.decode(o.optString("cert"), Base64.NO_WRAP), o.optBoolean("pw"))
        }.filter { it.id.isNotEmpty() && it.certDer.isNotEmpty() }
    }

    /** Creates an identity in the Rust core and stores its key encrypted. [password] may be empty (Keystore only). */
    fun create(ctx: Context, name: String, email: String, org: String, years: Int, password: String): Stored {
        val id = RustPdf.newIdentity(name.trim(), email.trim(), org.trim(), years)
        val inner = if (password.isEmpty()) id.keyDer else PasswordBox.encrypt(id.keyDer, password)
        val blob = keystoreEncrypt(inner)
        val stored = Stored(java.util.UUID.randomUUID().toString(), name.trim(), email.trim(), org.trim(),
            System.currentTimeMillis(), id.certDer, password.isNotEmpty())
        val all = readAll(ctx)
        all.put(JSONObject()
            .put("id", stored.id).put("name", stored.name).put("email", stored.email).put("org", stored.org)
            .put("created", stored.created).put("cert", Base64.encodeToString(id.certDer, Base64.NO_WRAP))
            .put("key", Base64.encodeToString(blob, Base64.NO_WRAP)).put("pw", stored.passwordProtected))
        writeAll(ctx, all)
        id.keyDer.fill(0)
        return stored
    }

    /** Decrypts the identity's key for one signing call. Throws with a readable message on a wrong password. */
    fun unlock(ctx: Context, stored: Stored, password: String): SignIdentity {
        val all = readAll(ctx)
        val o = (0 until all.length()).mapNotNull { all.optJSONObject(it) }.firstOrNull { it.optString("id") == stored.id }
            ?: error("This signing identity is no longer stored")
        var key = keystoreDecrypt(Base64.decode(o.optString("key"), Base64.NO_WRAP))
        if (stored.passwordProtected) {
            if (password.isEmpty()) error("Enter the identity password")
            key = try {
                PasswordBox.decrypt(key, password)
            } catch (e: Exception) {
                throw IllegalArgumentException("Wrong identity password")
            }
        }
        return SignIdentity(key, stored.certDer)
    }

    fun delete(ctx: Context, id: String) {
        val all = readAll(ctx)
        val kept = JSONArray()
        for (i in 0 until all.length()) all.optJSONObject(i)?.takeIf { it.optString("id") != id }?.let { kept.put(it) }
        writeAll(ctx, kept)
    }

    // ---- Android Keystore wrapping key (AES-256-GCM, never leaves the Keystore) ----

    private fun wrapKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build())
        return gen.generateKey()
    }

    /** iv (12 bytes) + ciphertext. */
    private fun keystoreEncrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, wrapKey())
        return cipher.iv + cipher.doFinal(plain)
    }

    private fun keystoreDecrypt(blob: ByteArray): ByteArray {
        require(blob.size > 12) { "The stored signing key is damaged" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, wrapKey(), GCMParameterSpec(128, blob, 0, 12))
        return cipher.doFinal(blob, 12, blob.size - 12)
    }
}

/**
 * Password layer for a signing key: PBKDF2-HMAC-SHA256 (210,000 rounds, 16-byte salt) + AES-256-GCM.
 * Blob is salt (16) + iv (12) + ciphertext. Pure JVM, so it is unit-tested.
 */
internal object PasswordBox {
    private const val ROUNDS = 210_000

    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ROUNDS, 256)
        return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
    }

    fun encrypt(plain: ByteArray, password: String): ByteArray {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt))
        return salt + cipher.iv + cipher.doFinal(plain)
    }

    fun decrypt(blob: ByteArray, password: String): ByteArray {
        require(blob.size > 28) { "damaged" }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(password, blob.copyOfRange(0, 16)), GCMParameterSpec(128, blob, 16, 12))
        return cipher.doFinal(blob, 28, blob.size - 28)
    }
}
