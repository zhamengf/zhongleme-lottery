package app.zhongjiangme.data

import android.content.Context
import android.provider.Settings
import android.util.Base64
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object VaultCrypto {
    private const val ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val IV_LEN = 12
    private const val TAG_BITS = 128
    private val SALT = "zhongjiangme-vault-v1".toByteArray(Charsets.UTF_8)

    fun encrypt(context: Context, plain: String): String {
        val iv = ByteArray(IV_LEN).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(context), GCMParameterSpec(TAG_BITS, iv))
        val packed = iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(packed, Base64.NO_WRAP)
    }

    fun decrypt(context: Context, packed: String): String {
        val raw = Base64.decode(packed, Base64.NO_WRAP)
        require(raw.size > IV_LEN) { "密文无效" }
        val iv = raw.copyOfRange(0, IV_LEN)
        val body = raw.copyOfRange(IV_LEN, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(context), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(body).toString(Charsets.UTF_8)
    }

    fun encryptShare(plain: String, code: String): String {
        val iv = ByteArray(IV_LEN).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, shareKey(code), GCMParameterSpec(TAG_BITS, iv))
        val packed = iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(packed, Base64.NO_WRAP or Base64.URL_SAFE)
    }

    fun decryptShare(packed: String, code: String): String {
        val raw = Base64.decode(packed, Base64.NO_WRAP or Base64.URL_SAFE)
        require(raw.size > IV_LEN) { "密文无效" }
        val iv = raw.copyOfRange(0, IV_LEN)
        val body = raw.copyOfRange(IV_LEN, raw.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, shareKey(code), GCMParameterSpec(TAG_BITS, iv))
        return cipher.doFinal(body).toString(Charsets.UTF_8)
    }

    fun randomShareCode(length: Int = 8): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        val random = SecureRandom()
        return buildString(length) {
            repeat(length) { append(alphabet[random.nextInt(alphabet.length)]) }
        }
    }

    private fun key(context: Context): SecretKeySpec {
        val androidId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID).orEmpty()
        val material = "${context.packageName}|$androidId"
        return derive(material, SALT)
    }

    private fun shareKey(code: String): SecretKeySpec {
        require(code.isNotBlank()) { "随机码无效" }
        return derive(code.trim(), "zhongjiangme-share-v2".toByteArray(Charsets.UTF_8))
    }

    private fun derive(material: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(material.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(bytes, "AES")
    }
}
