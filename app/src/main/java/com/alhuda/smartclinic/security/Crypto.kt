package com.alhuda.smartclinic.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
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
 * تشفير محلي:
 * - مفتاح رئيسي داخل Android Keystore (لا يخرج من الجهاز).
 * - كلمة سر قاعدة البيانات (SQLCipher) عشوائية ومشفرة بالمفتاح الرئيسي.
 * - النسخ الاحتياطية الداخلية مشفرة AES-GCM بمفتاح مشتق من نفس السر.
 */
object Crypto {
    private const val ALIAS = "alhuda_master_key"
    private const val PREFS = "secure"

    private fun masterKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    private fun gcmEncrypt(key: SecretKey, data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key)
        val iv = c.iv
        val out = c.doFinal(data)
        return byteArrayOf(iv.size.toByte()) + iv + out
    }

    private fun gcmDecrypt(key: SecretKey, blob: ByteArray): ByteArray {
        val n = blob[0].toInt()
        val iv = blob.copyOfRange(1, 1 + n)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return c.doFinal(blob, 1 + n, blob.size - 1 - n)
    }

    @Volatile private var cachedSecret: ByteArray? = null

    private fun secret(ctx: Context): ByteArray {
        cachedSecret?.let { return it }
        synchronized(this) {
            cachedSecret?.let { return it }
            val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val stored = prefs.getString("dbp", null)
            val raw: ByteArray = if (stored != null) {
                gcmDecrypt(masterKey(), Base64.decode(stored, Base64.NO_WRAP))
            } else {
                val r = ByteArray(32).also { SecureRandom().nextBytes(it) }
                prefs.edit().putString("dbp", Base64.encodeToString(gcmEncrypt(masterKey(), r), Base64.NO_WRAP)).commit()
                r
            }
            cachedSecret = raw
            return raw
        }
    }

    /** كلمة سر SQLCipher كنص hex (تفادي البايتات الصفرية). */
    fun dbPassphrase(ctx: Context): ByteArray =
        secret(ctx).joinToString("") { "%02x".format(it) }.toByteArray(Charsets.UTF_8)

    fun encryptBackup(ctx: Context, data: ByteArray): ByteArray =
        gcmEncrypt(SecretKeySpec(secret(ctx), "AES"), data)

    fun decryptBackup(ctx: Context, blob: ByteArray): ByteArray =
        gcmDecrypt(SecretKeySpec(secret(ctx), "AES"), blob)

    fun hashPin(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 120_000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun randomSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }
}
