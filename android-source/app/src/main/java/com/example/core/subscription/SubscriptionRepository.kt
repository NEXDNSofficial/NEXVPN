package com.example.core.subscription

import com.example.core.model.FixedSubscriptionCatalog
import com.example.core.model.PlanTier
import com.example.core.model.SubscriptionStatus
import com.example.core.model.SubscriptionTierCatalog
import com.example.core.network.WorkerApiClient
import com.example.core.security.DeviceIdentityProvider
import com.example.core.security.SecureSubscriptionCodeStore
import com.example.core.storage.PreferencesRepository
import kotlinx.coroutines.flow.Flow

sealed class ActivationAttemptResult {
  data object EmptyCode : ActivationAttemptResult()
  data object DeviceIdentityUnavailable : ActivationAttemptResult()
  data class Activated(val plan: PlanTier, val expiresAtEpochMs: Long) : ActivationAttemptResult()
  data class Failed(val message: String) : ActivationAttemptResult()
  data class BackendVerificationRequired(
    val workerBaseUrl: String,
    val deviceFingerprint: String,
  ) : ActivationAttemptResult()
}

sealed class LogoutAttemptResult {
  data class BackendReleaseRequired(val workerBaseUrl: String) : LogoutAttemptResult()
  data class Failed(val message: String) : LogoutAttemptResult()
  data object ClearedLocally : LogoutAttemptResult()
}

class SubscriptionRepository(
  private val preferencesRepository: PreferencesRepository,
  private val deviceIdentityProvider: DeviceIdentityProvider,
  private val workerApiClient: WorkerApiClient,
  private val codeStore: SecureSubscriptionCodeStore,
) {
  val catalog: List<SubscriptionTierCatalog> = FixedSubscriptionCatalog.tiers
  val subscriptionStatus: Flow<SubscriptionStatus> = preferencesRepository.subscriptionStatusFlow

  suspend fun activateCode(rawCode: String): ActivationAttemptResult {
    val sanitized = rawCode.trim().uppercase()
    if (sanitized.isEmpty()) return ActivationAttemptResult.EmptyCode
    val identity = deviceIdentityProvider.getOrCreateIdentity()
    if (!identity.isKeystoreBacked || identity.publicKeyBase64.isBlank()) {
      return ActivationAttemptResult.DeviceIdentityUnavailable
    }
    if (!sanitized.matches(Regex("NEX-[A-F0-9]{20}"))) {
      return ActivationAttemptResult.Failed("قالب کد اشتراک معتبر نیست.")
    }
    return runCatching {
      val activated = workerApiClient.activate(sanitized)
      val plan = when (activated.plan) {
        "NEX_4G_PREMIUM" -> PlanTier.PREMIUM_4G
        "NEX_5G_ULTIMATE" -> PlanTier.ULTIMATE_5G
        else -> error("Worker returned an unsupported subscription plan.")
      }
      codeStore.save(sanitized)
      preferencesRepository.saveVerifiedSubscription(plan, activated.activatedAt, activated.expiresAt)
      ActivationAttemptResult.Activated(plan, activated.expiresAt)
    }.getOrElse { error ->
      ActivationAttemptResult.Failed(error.message ?: "فعال‌سازی از سرور ناموفق بود.")
    }
  }

  suspend fun logoutAndReleaseDevice(hasActiveBoundSubscription: Boolean): LogoutAttemptResult {
    if (!hasActiveBoundSubscription) {
      codeStore.clear()
      preferencesRepository.clearDeviceSubscriptionBinding()
      return LogoutAttemptResult.ClearedLocally
    }
    val code = codeStore.read()
      ?: return LogoutAttemptResult.Failed("کد رمزگذاری‌شده اشتراک روی این دستگاه پیدا نشد.")
    return runCatching {
      workerApiClient.logout(code)
      codeStore.clear()
      preferencesRepository.clearDeviceSubscriptionBinding()
      LogoutAttemptResult.ClearedLocally
    }.getOrElse { error ->
      LogoutAttemptResult.Failed(error.message ?: "خروج از دستگاه قبلی ناموفق بود.")
    }
  }
}
