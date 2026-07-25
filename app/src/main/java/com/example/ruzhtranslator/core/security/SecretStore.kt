package com.example.ruzhtranslator.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface SecretStore {
    fun saveSecret(alias: String, value: String)
    fun readSecret(alias: String): String?
    fun deleteSecret(alias: String)
}

class AndroidKeystoreSecretStore(
    private val context: Context
) : SecretStore {

    private val prefsName = "ruzh_secret_store_prefs"
    private val keyAliasPrefix = "ruzh_key_"
    private val androidKeyStore = "AndroidKeyStore"
    private val cipherTransformation = "AES/GCM/NoPadding"

    private val prefs by lazy {
        context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    }

    @Synchronized
    override fun saveSecret(alias: String, value: String) {
        if (value.isBlank()) {
            deleteSecret(alias)
            return
        }
        try {
            val secretKey = getOrCreateSecretKey(alias)
            val cipher = Cipher.getInstance(cipherTransformation)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val encryptedBytes = cipher.doFinal(value.toByteArray(Charsets.UTF_8))

            val ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val cipherBase64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)

            prefs.edit()
                .putString("${alias}_iv", ivBase64)
                .putString("${alias}_cipher", cipherBase64)
                .apply()
        } catch (e: Exception) {
            deleteSecret(alias)
        }
    }

    @Synchronized
    override fun readSecret(alias: String): String? {
        val ivBase64 = prefs.getString("${alias}_iv", null) ?: return null
        val cipherBase64 = prefs.getString("${alias}_cipher", null) ?: return null
        return try {
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val encryptedBytes = Base64.decode(cipherBase64, Base64.NO_WRAP)
            val secretKey = getOrCreateSecretKey(alias)

            val cipher = Cipher.getInstance(cipherTransformation)
            val spec = GCMParameterSpec(128, iv)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, spec)

            val decryptedBytes = cipher.doFinal(encryptedBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            deleteSecret(alias)
            null
        }
    }

    @Synchronized
    override fun deleteSecret(alias: String) {
        prefs.edit()
            .remove("${alias}_iv")
            .remove("${alias}_cipher")
            .apply()
        try {
            val keyStore = KeyStore.getInstance(androidKeyStore).apply { load(null) }
            keyStore.deleteEntry(keyAliasPrefix + alias)
        } catch (_: Exception) {
        }
    }

    private fun getOrCreateSecretKey(alias: String): SecretKey {
        val fullAlias = keyAliasPrefix + alias
        val keyStore = KeyStore.getInstance(androidKeyStore).apply { load(null) }
        if (keyStore.containsAlias(fullAlias)) {
            val entry = keyStore.getEntry(fullAlias, null) as? KeyStore.SecretKeyEntry
            if (entry != null) {
                return entry.secretKey
            }
        }

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            androidKeyStore
        )
        val spec = KeyGenParameterSpec.Builder(
            fullAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}
