package app.koshelek.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Small encrypted storage for retailer tokens. The key never leaves Android Keystore. */
class EncryptedSessionStore(context: Context, private val retailer: String) {
    private val preferences = context.getSharedPreferences("retailer_sessions", Context.MODE_PRIVATE)
    private val alias = "koshelek.session.$retailer.aes-gcm.v1"

    @Synchronized fun read(): String? {
        return try {
            val iv = preferences.getString("$retailer.iv", null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return null
            val data = preferences.getString("$retailer.data", null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return null
            // Reading must never replace a missing key. Keep the ciphertext intact so
            // the caller can request a fresh login without mutating stored data.
            val existingKey = existingKey() ?: return null
            Cipher.getInstance(TRANSFORMATION).run {
                init(Cipher.DECRYPT_MODE, existingKey, GCMParameterSpec(128, iv))
                updateAAD(retailer.toByteArray())
                String(doFinal(data), Charsets.UTF_8)
            }
        } catch (_: Exception) { null }
    }

    @Synchronized fun write(value: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(retailer.toByteArray())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        check(preferences.edit().putString("$retailer.iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("$retailer.data", Base64.encodeToString(encrypted, Base64.NO_WRAP)).commit())
    }

    @Synchronized fun clear() { preferences.edit().remove("$retailer.iv").remove("$retailer.data").commit() }

    private fun key(): SecretKey {
        existingKey()?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
        }.generateKey()
    }

    private fun existingKey(): SecretKey? = KeyStore.getInstance("AndroidKeyStore")
        .apply { load(null) }.getKey(alias, null) as? SecretKey

    private companion object { const val TRANSFORMATION = "AES/GCM/NoPadding" }
}
