package com.example.core.subscription

import com.example.core.model.FixedSubscriptionCatalog
import com.example.core.model.SubscriptionStatus
import com.example.core.model.SubscriptionTierCatalog
import com.example.core.security.DeviceIdentityProvider
import com.example.core.storage.PreferencesRepository
import kotlinx.coroutines.flow.Flow

sealed class ActivationAttemptResult {
  data object EmptyCode : ActivationAttemptResult()

  data object DeviceIdentityUnavailable : ActivationAttemptResult()

  data class BackendVerificationRequired(
    val workerBaseUrl: String,
    val deviceFingerprint: String,
  ) : ActivationAttemptResult()
}

sealed class LogoutAttemptResult {
  data class BackendReleaseRequired(val workerBaseUrl: String) : LogoutAttemptResult()

  data object ClearedLocally : LogoutAttemptResult()
}

class SubscriptionRepository(
  private val preferencesRepository: PreferencesRepository,
  private val deviceIdentityProvider: DeviceIdentityProvider,
  private val workerBaseUrl: String = "https://nexvpn.alirezacxs89.workers.dev",
) {
  val catalog: List<SubscriptionTierCatalog> = FixedSubscriptionCatalog.tiers
  val subscriptionStatus: Flow<SubscriptionStatus> = preferencesRepository.subscriptionStatusFlow

  suspend fun activateCode(rawCode: String): ActivationAttemptResult {
    val sanitized = rawCode.trim()
    if (sanitized.isEmpty()) {
      return ActivationAttemptResult.EmptyCode
    }
    val identity = deviceIdentityProvider.getOrCreateIdentity()
    if (!identity.isKeystoreBacked || identity.publicKeyBase64.isBlank()) {
      return ActivationAttemptResult.DeviceIdentityUnavailable
    }

    // Strict specification rule: never invent Cloudflare Worker activation or challenge endpoints,
    // never store plaintext activation codes locally, and never fabricate activation success.
    return ActivationAttemptResult.BackendVerificationRequired(
      workerBaseUrl = workerBaseUrl,
      deviceFingerprint = identity.fingerprintShort,
    )
  }

  suspend fun logoutAndReleaseDevice(hasActiveBoundSubscription: Boolean): LogoutAttemptResult {
    return if (hasActiveBoundSubscription) {
      // Server-side device release requires verified Worker logout endpoint so original expiration
      // is preserved cleanly on D1.
      LogoutAttemptResult.BackendReleaseRequired(workerBaseUrl)
    } else {
      preferencesRepository.clearDeviceSubscriptionBinding()
      LogoutAttemptResult.ClearedLocally
    }
  }
}
