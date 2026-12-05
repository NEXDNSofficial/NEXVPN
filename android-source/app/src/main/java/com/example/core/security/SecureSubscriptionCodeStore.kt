package com.example.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Stores the subscription code encrypted with an Android Keystore AES-GCM key. */
class SecureSubscriptionCodeStore(context: Context) {
  private val preferences = context.getSharedPreferences("nexvpn_secure_subscription", Context.MODE_PRIVATE)

  @Synchronized
  fun save(code: String) {
    require(code.matches(Regex("NEX-[A-F0-9]{20}", RegexOption.IGNORE_CASE))) { "Invalid subscription code" }
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
    val encrypted = cipher.doFinal(code.trim().uppercase().toByteArray(Charsets.UTF_8))
    val packed = cipher.iv + encrypted
    check(preferences.edit().putString(KEY_CODE, Base64.encodeToString(packed, Base64.NO_WRAP)).commit()) {
      "Unable to persist encrypted subscription code"
    }
  }

  @Synchronized
  fun read(): String? = runCatching {
    val packed = Base64.decode(preferences.getString(KEY_CODE, null) ?: return null, Base64.NO_WRAP)
    require(packed.size > 12)
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, packed.copyOfRange(0, 12)))
    String(cipher.doFinal(packed.copyOfRange(12, packed.size)), Charsets.UTF_8)
  }.getOrNull()

  @Synchronized
  fun clear() {
    preferences.edit().remove(KEY_CODE).apply()
  }

  private fun getOrCreateKey(): SecretKey {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
    val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    generator.init(
      KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setRandomizedEncryptionRequired(true)
        .build(),
    )
    return generator.generateKey()
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "nexvpn_subscription_aes_gcm"
    private const val KEY_CODE = "encrypted_code"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
  }
}
