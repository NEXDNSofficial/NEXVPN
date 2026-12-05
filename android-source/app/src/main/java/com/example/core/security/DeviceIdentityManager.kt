package com.example.core.security

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

data class DeviceIdentitySnapshot(
  val keyAlias: String,
  val publicKeyBase64: String,
  val fingerprintShort: String,
  val isKeystoreBacked: Boolean,
  val isHardwareBacked: Boolean,
  val errorMessage: String? = null,
)

interface DeviceIdentityProvider {
  fun getOrCreateIdentity(): DeviceIdentitySnapshot

  fun signChallenge(challengeBytes: ByteArray): ByteArray?
}

class AndroidKeystoreDeviceIdentityManager(
  private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : DeviceIdentityProvider {

  override fun getOrCreateIdentity(): DeviceIdentitySnapshot {
    return runCatching {
      val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      if (!keyStore.containsAlias(keyAlias)) {
        generateP256KeyPair(keyAlias)
      }
      val entry = keyStore.getEntry(keyAlias, null) as? KeyStore.PrivateKeyEntry
        ?: error("Keystore entry unavailable")
      val pubBytes = entry.certificate.publicKey.encoded
      val digest = MessageDigest.getInstance("SHA-256").digest(pubBytes)
      val hexFingerprint =
        digest.take(8).joinToString("") { "%02X".format(it) }.chunked(4).joinToString("-")
      val base64Pub = android.util.Base64.encodeToString(pubBytes, android.util.Base64.NO_WRAP)
      val hardwareBacked = checkHardwareBacked(entry.privateKey)
      DeviceIdentitySnapshot(
        keyAlias = keyAlias,
        publicKeyBase64 = base64Pub,
        fingerprintShort = hexFingerprint,
        isKeystoreBacked = true,
        isHardwareBacked = hardwareBacked,
      )
    }.getOrElse { err ->
      DeviceIdentitySnapshot(
        keyAlias = keyAlias,
        publicKeyBase64 = "",
        fingerprintShort = "UNAVAILABLE",
        isKeystoreBacked = false,
        isHardwareBacked = false,
        errorMessage = err.message ?: "Keystore initialization failed",
      )
    }
  }

  override fun signChallenge(challengeBytes: ByteArray): ByteArray? {
    if (challengeBytes.isEmpty()) return null
    return runCatching {
      val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      if (!keyStore.containsAlias(keyAlias)) {
        generateP256KeyPair(keyAlias)
      }
      val privateKey = keyStore.getKey(keyAlias, null) as? PrivateKey ?: return null
      Signature.getInstance("SHA256withECDSA").run {
        initSign(privateKey)
        update(challengeBytes)
        sign()
      }
    }.getOrNull()
  }

  private fun generateP256KeyPair(alias: String) {
    val generator =
      KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
        alias,
        KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
      )
        .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
        .setDigests(KeyProperties.DIGEST_SHA256)
        .build()
    generator.initialize(spec)
    generator.generateKeyPair()
  }

  private fun checkHardwareBacked(privateKey: PrivateKey): Boolean {
    return runCatching {
      val factory = KeyFactory.getInstance(privateKey.algorithm, ANDROID_KEYSTORE)
      val keyInfo = factory.getKeySpec(privateKey, KeyInfo::class.java)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        keyInfo.securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT ||
          keyInfo.securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX
      } else {
        @Suppress("DEPRECATION")
        keyInfo.isInsideSecureHardware
      }
    }.getOrDefault(false)
  }

  companion object {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val DEFAULT_KEY_ALIAS = "nexvpn_device_p256_identity"
  }
}
