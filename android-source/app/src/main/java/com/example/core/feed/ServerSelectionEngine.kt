package com.example.core.feed

import com.example.core.model.PlanTier
import com.example.core.model.ServerNode
import com.example.core.model.ServerSelectionResult

class ServerSelectionEngine {

  /**
   * Automatically selects the best available server using verified feed records.
   * Never uses country selection, never invents locations, and never selects
   * disabled, unhealthy, malformed, or plan-incompatible nodes.
   */
  fun selectBestServer(
    servers: List<ServerNode>,
    userPlan: PlanTier,
  ): ServerSelectionResult {
    if (servers.isEmpty()) {
      return ServerSelectionResult.NoFeedAvailable
    }

    val eligible =
      servers.filter { node ->
        node.isValidRecord() &&
          node.isEnabled &&
          node.isHealthy &&
          !node.lastHealthCheckIso.isNullOrBlank() &&
          userPlan.canAccess(node.minPlanTier)
      }

    if (eligible.isEmpty()) {
      return ServerSelectionResult.NoHealthyEligibleServer
    }

    val best = eligible.maxByOrNull { scoreServer(it) } ?: return ServerSelectionResult.NoHealthyEligibleServer
    return ServerSelectionResult.Selected(best)
  }

  internal fun scoreServer(node: ServerNode): Double {
    val latencyScore = 1.0 / (1.0 + (node.latencyMs.coerceAtLeast(1) / 100.0))
    val headroomScore = (100 - node.loadPercent.coerceIn(0, 100)) / 100.0
    val reliabilityScore = node.successRate.coerceIn(0.0, 1.0)
    val capacityFactor = (node.capacity.coerceAtLeast(1).toDouble() / 1000.0).coerceIn(0.1, 1.0)
    return (reliabilityScore * 0.40) +
      (latencyScore * 0.30) +
      (headroomScore * 0.20) +
      (capacityFactor * 0.10)
  }
}
