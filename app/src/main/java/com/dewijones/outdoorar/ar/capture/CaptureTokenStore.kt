package com.dewijones.outdoorar.ar.capture

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.dewijones.outdoorar.BuildConfig
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class CaptureUploadConfig(
    val githubRepo: String = BuildConfig.DEFAULT_CAPTURE_REPO,
    val githubPat: String? = null,
) {
    val hasToken: Boolean
        get() = !githubPat.isNullOrBlank()
}

class CaptureTokenStore(
    context: Context,
) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadConfig(): CaptureUploadConfig {
        val repo = prefs.getString(KEY_REPO, null)?.trim().orEmpty().ifEmpty { BuildConfig.DEFAULT_CAPTURE_REPO }
        val encoded = prefs.getString(KEY_ENCRYPTED_PAT, null)
        val decrypted = encoded?.let { decryptTokenOrNull(it) }
        return CaptureUploadConfig(
            githubRepo = repo,
            githubPat = decrypted,
        )
    }

    fun saveConfig(
        repoSlug: String,
        pat: String?,
    ) {
        val cleanedRepo = repoSlug.trim().ifEmpty { BuildConfig.DEFAULT_CAPTURE_REPO }
        val editor = prefs.edit().putString(KEY_REPO, cleanedRepo)
        val cleanedPat = pat?.trim().orEmpty()
        if (cleanedPat.isEmpty()) {
            editor.remove(KEY_ENCRYPTED_PAT)
        } else {
            val encrypted = encryptToken(cleanedPat)
            editor.putString(KEY_ENCRYPTED_PAT, encrypted)
        }
        editor.apply()
    }

    fun clearPat() {
        prefs.edit().remove(KEY_ENCRYPTED_PAT).apply()
    }

    private fun encryptToken(plainText: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivEncoded = Base64.encodeToString(iv, Base64.NO_WRAP)
        val bodyEncoded = Base64.encodeToString(cipherText, Base64.NO_WRAP)
        return "$ivEncoded$IV_DELIMITER$bodyEncoded"
    }

    private fun decryptTokenOrNull(stored: String): String? =
        runCatching {
            val parts = stored.split(IV_DELIMITER)
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8)
        }.getOrNull()

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec =
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(AES_KEY_BITS)
                .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val PREFS_NAME = "outdoor_ar_capture_store"
        private const val KEY_REPO = "capture_github_repo"
        private const val KEY_ENCRYPTED_PAT = "capture_github_pat_gcm"
        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEY_ALIAS = "outdoor_ar_capture_pat_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val AES_KEY_BITS = 256
        private const val GCM_TAG_BITS = 128
        private const val IV_DELIMITER = ":"
    }
}
