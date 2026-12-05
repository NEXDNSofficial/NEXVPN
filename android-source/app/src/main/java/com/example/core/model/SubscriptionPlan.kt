package com.example.core.model

enum class PlanTier(
  val rank: Int,
  val displayName: String,
  val maxDownloadBytesPerSec: Long?,
) {
  FREE_3G(rank = 1, displayName = "NEX 3G FREE", maxDownloadBytesPerSec = 850L * 1024L),
  PREMIUM_4G(rank = 2, displayName = "NEX 4G PREMIUM", maxDownloadBytesPerSec = 2L * 1024L * 1024L),
  ULTIMATE_5G(rank = 3, displayName = "NEX 5G ULTIMATE", maxDownloadBytesPerSec = null);

  fun canAccess(requiredMinTier: PlanTier): Boolean = this.rank >= requiredMinTier.rank
}

data class PlanDurationPrice(
  val months: Int,
  val priceToman: Long,
)

data class SubscriptionTierCatalog(
  val tier: PlanTier,
  val isFreeForever: Boolean,
  val prices: List<PlanDurationPrice>,
)

object FixedSubscriptionCatalog {
  const val TELEGRAM_SUPPORT_URL = "https://t.me/ALRZNSB3"
  const val TELEGRAM_HANDLE = "@ALRZNSB3"

  val tiers: List<SubscriptionTierCatalog> =
    listOf(
      SubscriptionTierCatalog(
        tier = PlanTier.FREE_3G,
        isFreeForever = true,
        prices = emptyList(),
      ),
      SubscriptionTierCatalog(
        tier = PlanTier.PREMIUM_4G,
        isFreeForever = false,
        prices =
          listOf(
            PlanDurationPrice(months = 1, priceToman = 99_000L),
            PlanDurationPrice(months = 3, priceToman = 269_000L),
            PlanDurationPrice(months = 6, priceToman = 499_000L),
            PlanDurationPrice(months = 12, priceToman = 899_000L),
          ),
      ),
      SubscriptionTierCatalog(
        tier = PlanTier.ULTIMATE_5G,
        isFreeForever = false,
        prices =
          listOf(
            PlanDurationPrice(months = 1, priceToman = 149_000L),
            PlanDurationPrice(months = 3, priceToman = 399_000L),
            PlanDurationPrice(months = 6, priceToman = 749_000L),
            PlanDurationPrice(months = 12, priceToman = 1_399_000L),
          ),
      ),
    )
}
