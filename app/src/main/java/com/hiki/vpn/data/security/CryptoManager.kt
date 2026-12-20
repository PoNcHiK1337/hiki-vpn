package com.hiki.vpn.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Шифрование чувствительных строк (параметры протокола, исходная ссылка).
 * Реализация по умолчанию — AES-256-GCM с ключом в Android Keystore.
 */
interface CryptoManager {
    fun encrypt(plaintext: String): String

    /** Возвращает null, если расшифровать не удалось (ключ утерян/данные повреждены). */
    fun decrypt(payload: String): String?
}

/**
 * AES-256-GCM, ключ генерируется внутри Android Keystore и не покидает его.
 * Формат: "v1:" + Base64(ivLen(1 байт) || iv || ciphertext+tag).
 */
class KeystoreCryptoManager : CryptoManager {

    private val lock = Any()

    override fun encrypt(plaintext: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return PREFIX + Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    override fun decrypt(payload: String): String? {
        if (!payload.startsWith(PREFIX)) return null
        return runCatching {
            val combined = Base64.decode(payload.removePrefix(PREFIX), Base64.NO_WRAP)
            require(combined.size > 2) { "payload too short" }
            val ivLen = combined[0].toInt() and 0xFF
            require(ivLen in 12..16 && 1 + ivLen < combined.size) { "bad iv length" }
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.onFailure { Log.w(TAG, "Не удалось расшифровать данные", it) }.getOrNull()
    }

    private fun getOrCreateKey(): SecretKey = synchronized(lock) {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(false)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        generator.generateKey()
    }

    companion object {
        private const val TAG = "HikiCrypto"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "hiki_vpn_master_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private val PREFIX = "v1:"
    }
}
