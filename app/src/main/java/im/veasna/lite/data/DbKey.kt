package im.veasna.lite.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The 32-byte key that locks the account database. It is made once, at random, and kept on disk
 * only wrapped by a key in the Android Keystore, which never leaves the phone's secure hardware.
 */
object DbKey {
    private const val ALIAS = "veasna-db-key"
    private const val FILE = "db-key.bin"

    private fun wrapper(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    /** The key, if one was made on this phone. */
    fun load(context: Context): ByteArray? {
        val f = File(context.filesDir, FILE)
        if (!f.exists()) return null
        val blob = f.readBytes()
        if (blob.size < 13) return null
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, wrapper(), GCMParameterSpec(128, blob, 0, 12))
        return c.doFinal(blob, 12, blob.size - 12)
    }

    /** Makes a new key and keeps it (wrapped). Used once, when an account is made on this phone. */
    fun create(context: Context): ByteArray {
        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, wrapper())
        val sealed = c.doFinal(key)
        val tmp = File(context.filesDir, "$FILE.new")
        tmp.writeBytes(c.iv + sealed)
        tmp.renameTo(File(context.filesDir, FILE))
        return key
    }

    /** The key for a new account: the one already made, or a new one. */
    fun forNewAccount(context: Context): ByteArray = load(context) ?: create(context)
}
