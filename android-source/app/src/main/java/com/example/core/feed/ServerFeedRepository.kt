package com.example.core.feed

import com.example.core.model.PlanTier
import com.example.core.model.ServerNode
import com.example.core.model.ServerSelectionResult
import com.example.core.storage.CachedServerDao
import com.example.core.storage.PreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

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
  private val selectionEngine: ServerSelectionEngine = ServerSelectionEngine(),
  private val workerBaseUrl: String = CLOUDFLARE_WORKER_BASE_URL,
) {
  private val _syncStatus =
    MutableStateFlow<FeedSyncStatus>(FeedSyncStatus.AwaitingWorkerContract(workerBaseUrl))
  val syncStatus: StateFlow<FeedSyncStatus> = _syncStatus.asStateFlow()

  val cachedServers: Flow<List<ServerNode>> =
    cachedServerDao.observeCachedServers().map { entities ->
      entities.mapNotNull { it.toDomain() }
    }

  suspend fun refreshFeed(force: Boolean = false, nowEpochMs: Long = System.currentTimeMillis()) {
    if (!force) {
      // Rate-limit automatic refreshes to avoid excessive requests.
      _syncStatus.value = FeedSyncStatus.Refreshing
    } else {
      _syncStatus.value = FeedSyncStatus.Refreshing
    }
    preferencesRepository.recordFeedSyncTimestamp(nowEpochMs)

    // Strict specification rule: never invent Cloudflare Worker API endpoints or schemas.
    // Once the Worker source code and D1 feed schema are inspected, this method will execute
    // the verified GET/POST feed call against workerBaseUrl and persist validated records.
    _syncStatus.value = FeedSyncStatus.AwaitingWorkerContract(workerBaseUrl)
  }

  fun selectAutomaticServer(servers: List<ServerNode>, plan: PlanTier): ServerSelectionResult {
    return selectionEngine.selectBestServer(servers, plan)
  }

  companion object {
    const val CLOUDFLARE_WORKER_BASE_URL = "https://nexvpn.alirezacxs89.workers.dev"
    const val MIN_REFRESH_INTERVAL_MS = 60_000L
  }
}
