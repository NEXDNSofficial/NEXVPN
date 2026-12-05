package com.example.core.vpn

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Process
import androidx.core.content.ContextCompat
import com.example.R
import com.example.core.feed.ServerFeedRepository
import com.example.core.model.ConnectionState
import com.example.core.model.PlanTier
import com.example.core.model.ServerNode
import com.example.core.model.ServerSelectionResult
import com.example.core.model.TrafficStats
import com.example.core.storage.ConnectionHistoryDao
import com.example.core.storage.ConnectionRecordEntity
import com.example.core.storage.PreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class VpnRuntimeUiState(
  val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
  val selectedServer: ServerNode? = null,
  val trafficStats: TrafficStats = TrafficStats(),
  val errorMessage: String? = null,
  val isAwaitingOperationalGateway: Boolean = true,
)

class VpnController(
  private val context: Context,
  private val tunnelDriver: TunnelDriver,
  private val feedRepository: ServerFeedRepository,
  private val preferencesRepository: PreferencesRepository,
  private val historyDao: ConnectionHistoryDao,
  private val notificationManager: NexVpnNotificationManager,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val _uiState =
    MutableStateFlow(
      VpnRuntimeUiState(
        isAwaitingOperationalGateway = !tunnelDriver.isProtocolConfigured(),
      ),
    )
  val uiState: StateFlow<VpnRuntimeUiState> = _uiState.asStateFlow()

  private var telemetryJob: Job? = null
  private var sessionStartEpochMs: Long = 0L
  private var sessionPlanTier: PlanTier = PlanTier.FREE_3G

  fun prepareVpnPermission(): Intent? = VpnService.prepare(context)

  fun requestConnect() {
    val current = _uiState.value.connectionState
    if (current == ConnectionState.CONNECTED || current == ConnectionState.CONNECTING) return
    _uiState.update {
      it.copy(
        connectionState = ConnectionState.CONNECTING,
        errorMessage = null,
      )
    }
    val intent = NexVpnService.buildConnectIntent(context)
    ContextCompat.startForegroundService(context, intent)
  }

  fun requestDisconnect() {
    val current = _uiState.value.connectionState
    if (current == ConnectionState.DISCONNECTED || current == ConnectionState.DISCONNECTING) return
    _uiState.update { it.copy(connectionState = ConnectionState.DISCONNECTING) }
    context.startService(NexVpnService.buildDisconnectIntent(context))
  }

  fun onPermissionDenied() {
    _uiState.update {
      it.copy(
        connectionState = ConnectionState.ERROR,
        errorMessage = context.getString(R.string.error_vpn_permission_denied),
      )
    }
  }

  suspend fun executeServiceConnect(service: VpnService, initiatedByApp: Boolean): Boolean {
    val settings = preferencesRepository.settingsFlow.first()
    val subscription = preferencesRepository.subscriptionStatusFlow.first()
    sessionPlanTier = subscription.activePlan

    // Always attempt a fresh authenticated feed sync before choosing a gateway. This keeps
    // activation, device-bound authorization, and the server list in one connect flow.
    runCatching { feedRepository.refreshFeed(force = true) }

    if (!tunnelDriver.isProtocolConfigured()) {
      val msg = context.getString(R.string.error_no_operational_gateway)
      _uiState.update {
        it.copy(
          connectionState = ConnectionState.ERROR,
          errorMessage = msg,
          isAwaitingOperationalGateway = true,
        )
      }
      notificationManager.postEventNotification(
        notificationId = NexVpnNotificationManager.EVENT_NOTIFICATION_ID,
        title = context.getString(R.string.notif_title_error),
        message = msg,
        notificationsEnabled = settings.notificationsEnabled && settings.notifyOnError,
      )
      return false
    }

    val cachedServers = feedRepository.cachedServers.first()
    val selection = feedRepository.selectAutomaticServer(cachedServers, subscription.activePlan)
    val chosenServer =
      when (selection) {
        is ServerSelectionResult.Selected -> selection.server
        ServerSelectionResult.NoFeedAvailable,
        ServerSelectionResult.NoHealthyEligibleServer -> {
          val msg = context.getString(R.string.home_no_verified_server)
          _uiState.update {
            it.copy(
              connectionState = ConnectionState.ERROR,
              selectedServer = null,
              errorMessage = msg,
            )
          }
          notificationManager.postEventNotification(
            notificationId = NexVpnNotificationManager.EVENT_NOTIFICATION_ID,
            title = context.getString(R.string.notif_title_error),
            message = msg,
            notificationsEnabled = settings.notificationsEnabled && settings.notifyOnError,
          )
          return false
        }
      }

    _uiState.update { it.copy(selectedServer = chosenServer) }
    return when (val result = tunnelDriver.establishTunnel(service, chosenServer)) {
      is TunnelSessionResult.Established -> {
        sessionStartEpochMs = System.currentTimeMillis()
        _uiState.update {
          it.copy(
            connectionState = ConnectionState.CONNECTED,
            errorMessage = null,
          )
        }
        startTelemetryLoop()
        notificationManager.postEventNotification(
          notificationId = NexVpnNotificationManager.EVENT_NOTIFICATION_ID,
          title = context.getString(R.string.notif_title_connected),
          message = chosenServer.label,
          notificationsEnabled = settings.notificationsEnabled && settings.notifyOnConnect,
        )
        true
      }
      is TunnelSessionResult.Failure -> {
        _uiState.update {
          it.copy(
            connectionState = ConnectionState.ERROR,
            errorMessage = result.detail,
          )
        }
        notificationManager.postEventNotification(
          notificationId = NexVpnNotificationManager.EVENT_NOTIFICATION_ID,
          title = context.getString(R.string.notif_title_error),
          message = result.detail,
          notificationsEnabled = settings.notificationsEnabled && settings.notifyOnError,
        )
        false
      }
    }
  }

  suspend fun disconnectFromService() {
    finalizeSessionIfConnected(statusSummary = "DISCONNECTED")
    tunnelDriver.closeTunnel()
    _uiState.update {
      it.copy(
        connectionState = ConnectionState.DISCONNECTED,
        trafficStats = TrafficStats(),
      )
    }
    val settings = preferencesRepository.settingsFlow.first()
    notificationManager.postEventNotification(
      notificationId = NexVpnNotificationManager.EVENT_NOTIFICATION_ID,
      title = context.getString(R.string.notif_title_disconnected),
      message = context.getString(R.string.state_disconnected),
      notificationsEnabled = settings.notificationsEnabled && settings.notifyOnDisconnect,
    )
  }

  suspend fun handleSystemRevoke() {
    finalizeSessionIfConnected(statusSummary = "REVOKED_BY_SYSTEM")
    tunnelDriver.closeTunnel()
    _uiState.update {
      it.copy(
        connectionState = ConnectionState.DISCONNECTED,
        trafficStats = TrafficStats(),
      )
    }
  }

  suspend fun onNetworkAvailabilityChanged(available: Boolean) {
    val state = _uiState.value.connectionState
    val settings = preferencesRepository.settingsFlow.first()
    if (!available && state == ConnectionState.CONNECTED && settings.autoReconnect) {
      _uiState.update { it.copy(connectionState = ConnectionState.RECONNECTING) }
    } else if (available && state == ConnectionState.RECONNECTING && settings.autoReconnect) {
      if (!tunnelDriver.isProtocolConfigured()) {
        _uiState.update {
          it.copy(
            connectionState = ConnectionState.ERROR,
            errorMessage = context.getString(R.string.error_no_operational_gateway),
          )
        }
      }
    }
  }

  private fun startTelemetryLoop() {
    telemetryJob?.cancel()
    val uid = Process.myUid()
    var lastRx = android.net.TrafficStats.getUidRxBytes(uid).coerceAtLeast(0L)
    var lastTx = android.net.TrafficStats.getUidTxBytes(uid).coerceAtLeast(0L)
    val baseRx = lastRx
    val baseTx = lastTx

    telemetryJob =
      scope.launch {
        while (isActive && _uiState.value.connectionState == ConnectionState.CONNECTED) {
          delay(1_000L)
          val nowRx = android.net.TrafficStats.getUidRxBytes(uid).coerceAtLeast(baseRx)
          val nowTx = android.net.TrafficStats.getUidTxBytes(uid).coerceAtLeast(baseTx)
          val dlPerSec = (nowRx - lastRx).coerceAtLeast(0L)
          val ulPerSec = (nowTx - lastTx).coerceAtLeast(0L)
          lastRx = nowRx
          lastTx = nowTx
          val elapsedSec =
            ((System.currentTimeMillis() - sessionStartEpochMs) / 1000L).coerceAtLeast(0L)
          _uiState.update {
            it.copy(
              trafficStats =
                TrafficStats(
                  downloadBytesPerSec = dlPerSec,
                  uploadBytesPerSec = ulPerSec,
                  sessionDownloadedBytes = (nowRx - baseRx).coerceAtLeast(0L),
                  sessionUploadedBytes = (nowTx - baseTx).coerceAtLeast(0L),
                  sessionDurationSeconds = elapsedSec,
                ),
            )
          }
        }
      }
  }

  private suspend fun finalizeSessionIfConnected(statusSummary: String) {
    telemetryJob?.cancel()
    telemetryJob = null
    if (sessionStartEpochMs <= 0L) return
    val server = _uiState.value.selectedServer ?: return
    val stats = _uiState.value.trafficStats
    val endedAt = System.currentTimeMillis()
    historyDao.insertRecord(
      ConnectionRecordEntity(
        serverId = server.id,
        serverLabel = server.label,
        protocol = server.protocol,
        planTierName = sessionPlanTier.displayName,
        startedAtEpochMs = sessionStartEpochMs,
        endedAtEpochMs = endedAt,
        durationSeconds = stats.sessionDurationSeconds,
        downloadedBytes = stats.sessionDownloadedBytes,
        uploadedBytes = stats.sessionUploadedBytes,
        statusSummary = statusSummary,
      ),
    )
    sessionStartEpochMs = 0L
  }
}
