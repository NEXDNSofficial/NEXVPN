package com.example.core.model

enum class ConnectionState {
  DISCONNECTED,
  CONNECTING,
  CONNECTED,
  RECONNECTING,
  DISCONNECTING,
  ERROR,
}

data class TrafficStats(
  val downloadBytesPerSec: Long = 0L,
  val uploadBytesPerSec: Long = 0L,
  val sessionDownloadedBytes: Long = 0L,
  val sessionUploadedBytes: Long = 0L,
  val sessionDurationSeconds: Long = 0L,
)

data class ServerNode(
  val id: String,
  val label: String,
  val endpointHost: String,
  val endpointPort: Int,
  val protocol: String,
  val minPlanTier: PlanTier,
  val isEnabled: Boolean,
  val isHealthy: Boolean,
  val latencyMs: Int,
  val loadPercent: Int,
  val capacity: Int,
  val successRate: Double,
  val lastHealthCheckIso: String?,
  val feedVersion: Long,
  val rawConfig: String = "",
) {
  fun isValidRecord(): Boolean {
    return id.isNotBlank() &&
      label.isNotBlank() &&
      endpointHost.isNotBlank() &&
      endpointPort in 1..65535 &&
      protocol.isNotBlank() &&
      latencyMs >= 0 &&
      loadPercent in 0..100 &&
      capacity > 0 &&
      successRate in 0.0..1.0 &&
      feedVersion > 0L
  }
}

sealed class ServerSelectionResult {
  data class Selected(val server: ServerNode) : ServerSelectionResult()

  data object NoFeedAvailable : ServerSelectionResult()

  data object NoHealthyEligibleServer : ServerSelectionResult()
}

enum class SubscriptionVerificationStatus {
  FREE_TIER_DEFAULT,
  VERIFIED_ACTIVE,
  EXPIRED,
  REVOKED,
  BACKEND_UNVERIFIED,
}

data class SubscriptionStatus(
  val activePlan: PlanTier = PlanTier.FREE_3G,
  val status: SubscriptionVerificationStatus = SubscriptionVerificationStatus.FREE_TIER_DEFAULT,
  val serverActivatedAtIso: String? = null,
  val serverExpiresAtIso: String? = null,
  val isBoundToCurrentDevice: Boolean = false,
)

enum class AppLanguage(val code: String) {
  PERSIAN("fa"),
  ENGLISH("en"),
}

enum class GlassThemeStyle {
  OBSIDIAN_GLASS,
  DEEP_NAVY_GLASS,
}

data class AppSettings(
  val language: AppLanguage = AppLanguage.PERSIAN,
  val themeStyle: GlassThemeStyle = GlassThemeStyle.OBSIDIAN_GLASS,
  val autoConnect: Boolean = false,
  val autoReconnect: Boolean = true,
  val notificationsEnabled: Boolean = true,
  val notifyOnConnect: Boolean = true,
  val notifyOnDisconnect: Boolean = true,
  val notifyOnError: Boolean = true,
  val notifyOnExpiry: Boolean = true,
)
