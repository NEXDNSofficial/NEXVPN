package com.example.core.feed

import android.net.Uri
import android.util.Base64
import com.example.core.model.PlanTier
import com.example.core.model.ServerNode
import com.example.core.model.ServerSelectionResult
import com.example.core.network.WorkerApiClient
import com.example.core.security.SecureSubscriptionCodeStore
import com.example.core.storage.CachedServerDao
import com.example.core.storage.CachedServerEntity
import com.example.core.storage.PreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.time.Instant

sealed class FeedSyncStatus {
  data object Idle : FeedSyncStatus()
  data object Refreshing : FeedSyncStatus()
  data class AwaitingWorkerContract(val workerBaseUrl: String) : FeedSyncStatus()
  data class Synced(val feedVersion: Long, val serverCount: Int) : FeedSyncStatus()
  data class Error(val message: String) : FeedSyncStatus()
}

class ServerFeedRepository(
  private val cachedServerDao: CachedServerDao,
  private val preferencesRepository: PreferencesRepository,
  private val workerApiClient: WorkerApiClient,
  private val codeStore: SecureSubscriptionCodeStore,
  private val selectionEngine: ServerSelectionEngine = ServerSelectionEngine(),
  private val workerBaseUrl: String = WorkerApiClient.DEFAULT_BASE_URL,
) {
  private val _syncStatus = MutableStateFlow<FeedSyncStatus>(FeedSyncStatus.Idle)
  val syncStatus: StateFlow<FeedSyncStatus> = _syncStatus.asStateFlow()

  val cachedServers: Flow<List<ServerNode>> =
    cachedServerDao.observeCachedServers().map { entities ->
      entities.mapNotNull { it.toDomain() }
    }

  suspend fun refreshFeed(force: Boolean = false, nowEpochMs: Long = System.currentTimeMillis()) {
    val lastSync = preferencesRepository.feedLastSyncEpochMsFlow.first()
    if (!force && lastSync > 0L && nowEpochMs - lastSync < MIN_REFRESH_INTERVAL_MS) return
    _syncStatus.value = FeedSyncStatus.Refreshing
    val code = codeStore.read()
    if (code.isNullOrBlank()) {
      _syncStatus.value = FeedSyncStatus.Error("برای دریافت سرورها ابتدا کد اشتراک را فعال کنید.")
      return
    }
    try {
      val remote = workerApiClient.fetchServers(code)
      val version = remote.maxOfOrNull { it.checkedAt } ?: nowEpochMs
      val entities = remote.mapNotNull { item ->
        val endpoint = parseEndpoint(item.protocol, item.config) ?: return@mapNotNull null
        val minimumTier = when (item.country) {
          "FR", "NZ" -> PlanTier.FREE_3G
          else -> PlanTier.PREMIUM_4G
        }
        CachedServerEntity(
          id = item.id,
          label = "${item.country} • ${item.protocol.uppercase()}",
          endpointHost = endpoint.first,
          endpointPort = endpoint.second,
          protocol = item.protocol,
          minPlanTier = minimumTier.name,
          isEnabled = true,
          isHealthy = true,
          latencyMs = item.latencyMs.coerceAtLeast(0),
          loadPercent = 0,
          capacity = 1,
          successRate = 1.0,
          lastHealthCheckIso = runCatching { Instant.ofEpochMilli(item.checkedAt).toString() }.getOrNull(),
          feedVersion = version.coerceAtLeast(1L),
          rawConfig = item.config,
        )
      }
      cachedServerDao.clearServers()
      if (entities.isNotEmpty()) cachedServerDao.upsertServers(entities)
      preferencesRepository.recordFeedSyncTimestamp(nowEpochMs)
      _syncStatus.value = FeedSyncStatus.Synced(version, entities.size)
    } catch (error: Exception) {
      _syncStatus.value = FeedSyncStatus.Error(error.message ?: "دریافت فهرست سرورها ناموفق بود.")
    }
  }

  private fun parseEndpoint(protocol: String, config: String): Pair<String, Int>? {
    if (protocol.equals("vmess", true)) {
      val encoded = config.removePrefix("vmess://").substringBefore('#')
      val decoded = runCatching { String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8) }.getOrNull()
      if (decoded != null) {
        val json = runCatching { JSONObject(decoded) }.getOrNull()
        val host = json?.optString("add").orEmpty()
        val port = json?.optString("port")?.toIntOrNull() ?: json?.optInt("port", -1) ?: -1
        if (host.isNotBlank() && port in 1..65535) return host to port
      }
    }
    val uri = runCatching { Uri.parse(config) }.getOrNull() ?: return null
    val host = uri.host ?: return null
    val port = uri.port
    if (port !in 1..65535) return null
    return host to port
  }

  fun selectAutomaticServer(servers: List<ServerNode>, plan: PlanTier): ServerSelectionResult {
    return selectionEngine.selectBestServer(servers, plan)
  }

  companion object {
    const val MIN_REFRESH_INTERVAL_MS = 60_000L
  }
}
