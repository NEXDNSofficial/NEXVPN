package com.example

import com.example.core.feed.ServerSelectionEngine
import com.example.core.model.FixedSubscriptionCatalog
import com.example.core.model.PlanTier
import com.example.core.model.ServerNode
import com.example.core.model.ServerSelectionResult
import com.example.core.vpn.GatewayVerificationPendingDriver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NexVpnCoreUnitTest {

  private val selectionEngine = ServerSelectionEngine()

  @Test
  fun fixedSubscriptionPricesAndSpeedCapsMatchSpec() {
    assertEquals(850L * 1024L, PlanTier.FREE_3G.maxDownloadBytesPerSec)
    assertEquals(2L * 1024L * 1024L, PlanTier.PREMIUM_4G.maxDownloadBytesPerSec)
    assertNull(PlanTier.ULTIMATE_5G.maxDownloadBytesPerSec)

    val premium = FixedSubscriptionCatalog.tiers.first { it.tier == PlanTier.PREMIUM_4G }
    assertEquals(listOf(99_000L, 269_000L, 499_000L, 899_000L), premium.prices.map { it.priceToman })

    val ultimate = FixedSubscriptionCatalog.tiers.first { it.tier == PlanTier.ULTIMATE_5G }
    assertEquals(
      listOf(149_000L, 399_000L, 749_000L, 1_399_000L),
      ultimate.prices.map { it.priceToman },
    )
    assertEquals("https://t.me/ALRZNSB3", FixedSubscriptionCatalog.TELEGRAM_SUPPORT_URL)
  }

  @Test
  fun selectionEngineReturnsNoFeedWhenEmpty() {
    val result = selectionEngine.selectBestServer(emptyList(), PlanTier.ULTIMATE_5G)
    assertEquals(ServerSelectionResult.NoFeedAvailable, result)
  }

  @Test
  fun selectionEngineIgnoresUnhealthyMalformedAndIncompatibleNodes() {
    val malformed =
      ServerNode(
        id = "",
        label = "bad",
        endpointHost = "198.51.100.1",
        endpointPort = 443,
        protocol = "verified",
        minPlanTier = PlanTier.FREE_3G,
        isEnabled = true,
        isHealthy = true,
        latencyMs = 10,
        loadPercent = 10,
        capacity = 1000,
        successRate = 1.0,
        lastHealthCheckIso = "2026-12-05T10:00:00Z",
        feedVersion = 1L,
      )
    val unhealthy =
      malformed.copy(id = "node-unhealthy", label = "Unhealthy", isHealthy = false)
    val ultimateOnly =
      malformed.copy(
        id = "node-ultimate",
        label = "Ultimate",
        minPlanTier = PlanTier.ULTIMATE_5G,
      )
    val eligibleSlow =
      malformed.copy(
        id = "node-free-slow",
        label = "Free Slow",
        latencyMs = 240,
        loadPercent = 70,
      )
    val eligibleFast =
      malformed.copy(
        id = "node-free-fast",
        label = "Free Fast",
        latencyMs = 35,
        loadPercent = 20,
      )

    val result =
      selectionEngine.selectBestServer(
        servers = listOf(malformed, unhealthy, ultimateOnly, eligibleSlow, eligibleFast),
        userPlan = PlanTier.FREE_3G,
      )
    assertTrue(result is ServerSelectionResult.Selected)
    assertEquals("node-free-fast", (result as ServerSelectionResult.Selected).server.id)
  }

  @Test
  fun pendingDriverNeverClaimsProtocolConfigured() {
    val driver = GatewayVerificationPendingDriver()
    assertFalse(driver.isProtocolConfigured())
  }
}
