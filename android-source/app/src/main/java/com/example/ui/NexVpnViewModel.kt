package com.example.ui

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.core.feed.FeedSyncStatus
import com.example.core.model.AppLanguage
import com.example.core.model.AppSettings
import com.example.core.model.GlassThemeStyle
import com.example.core.model.ServerNode
import com.example.core.model.ServerSelectionResult
import com.example.core.model.SubscriptionStatus
import com.example.core.model.SubscriptionTierCatalog
import com.example.core.security.DeviceIdentitySnapshot
import com.example.core.storage.AggregateTrafficStats
import com.example.core.storage.ConnectionRecordEntity
import com.example.core.subscription.ActivationAttemptResult
import com.example.core.subscription.LogoutAttemptResult
import com.example.core.vpn.SystemDiagnosticsReport
import com.example.core.vpn.VpnRuntimeUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class NexVpnMainUiState(
  val settings: AppSettings = AppSettings(),
  val subscription: SubscriptionStatus = SubscriptionStatus(),
  val vpnRuntime: VpnRuntimeUiState = VpnRuntimeUiState(),
  val feedSyncStatus: FeedSyncStatus = FeedSyncStatus.Idle,
  val cachedServers: List<ServerNode> = emptyList(),
  val automaticSelection: ServerSelectionResult = ServerSelectionResult.NoFeedAvailable,
  val aggregateStats: AggregateTrafficStats = AggregateTrafficStats(0L, 0L, 0L, 0),
  val history: List<ConnectionRecordEntity> = emptyList(),
  val deviceIdentity: DeviceIdentitySnapshot? = null,
)

class NexVpnViewModel(
  private val container: AppContainer,
) : ViewModel() {

  private val _activationMessage = MutableStateFlow<ActivationAttemptResult?>(null)
  val activationMessage: StateFlow<ActivationAttemptResult?> = _activationMessage.asStateFlow()

  private val _logoutMessage = MutableStateFlow<LogoutAttemptResult?>(null)
  val logoutMessage: StateFlow<LogoutAttemptResult?> = _logoutMessage.asStateFlow()

  private val _diagnosticsReport = MutableStateFlow<SystemDiagnosticsReport?>(null)
  val diagnosticsReport: StateFlow<SystemDiagnosticsReport?> = _diagnosticsReport.asStateFlow()

  val subscriptionCatalog: List<SubscriptionTierCatalog> = container.subscriptionRepository.catalog

  private val deviceIdentity = MutableStateFlow(container.deviceIdentityProvider.getOrCreateIdentity())

  val uiState: StateFlow<NexVpnMainUiState> =
    combine(
      container.preferencesRepository.settingsFlow,
      container.subscriptionRepository.subscriptionStatus,
      container.vpnController.uiState,
      container.serverFeedRepository.syncStatus,
      container.serverFeedRepository.cachedServers,
    ) { settings, subscription, vpnRuntime, feedSync, servers ->
      NexVpnMainUiState(
        settings = settings,
        subscription = subscription,
        vpnRuntime = vpnRuntime,
        feedSyncStatus = feedSync,
        cachedServers = servers,
        automaticSelection =
          container.serverFeedRepository.selectAutomaticServer(servers, subscription.activePlan),
        deviceIdentity = deviceIdentity.value,
      )
    }
      .combine(container.database.connectionHistoryDao().observeAggregateStats()) { state, agg ->
        state.copy(aggregateStats = agg)
      }
      .combine(container.database.connectionHistoryDao().observeHistory()) { state, history ->
        state.copy(history = history)
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = NexVpnMainUiState(deviceIdentity = deviceIdentity.value),
      )

  init {
    viewModelScope.launch { container.serverFeedRepository.refreshFeed(force = false) }
  }

  fun prepareVpnPermission(): Intent? = container.vpnController.prepareVpnPermission()

  fun connectVpn() = container.vpnController.requestConnect()

  fun disconnectVpn() = container.vpnController.requestDisconnect()

  fun onVpnPermissionDenied() = container.vpnController.onPermissionDenied()

  fun refreshServerFeed() {
    viewModelScope.launch { container.serverFeedRepository.refreshFeed(force = true) }
  }

  fun submitActivationCode(code: String) {
    viewModelScope.launch {
      val result = container.subscriptionRepository.activateCode(code)
      _activationMessage.value = result
      if (result is ActivationAttemptResult.Activated) {
        container.serverFeedRepository.refreshFeed(force = true)
      }
    }
  }

  fun clearActivationFeedback() {
    _activationMessage.value = null
  }

  fun requestLogoutRelease() {
    viewModelScope.launch {
      val bound = uiState.value.subscription.isBoundToCurrentDevice
      _logoutMessage.value = container.subscriptionRepository.logoutAndReleaseDevice(bound)
    }
  }

  fun clearLogoutFeedback() {
    _logoutMessage.value = null
  }

  fun setLanguage(language: AppLanguage) {
    viewModelScope.launch { container.preferencesRepository.setLanguage(language) }
  }

  fun setThemeStyle(style: GlassThemeStyle) {
    viewModelScope.launch { container.preferencesRepository.setThemeStyle(style) }
  }

  fun setAutoConnect(enabled: Boolean) {
    viewModelScope.launch { container.preferencesRepository.setAutoConnect(enabled) }
  }

  fun setAutoReconnect(enabled: Boolean) {
    viewModelScope.launch { container.preferencesRepository.setAutoReconnect(enabled) }
  }

  fun setNotificationsEnabled(enabled: Boolean) {
    viewModelScope.launch { container.preferencesRepository.setNotificationsEnabled(enabled) }
  }

  fun clearHistory() {
    viewModelScope.launch { container.database.connectionHistoryDao().clearAll() }
  }

  fun runDiagnostics() {
    viewModelScope.launch {
      val cachedCount = uiState.value.cachedServers.size
      _diagnosticsReport.value =
        withContext(Dispatchers.IO) {
          container.diagnosticsCollector.collect(cachedServerCount = cachedCount)
        }
    }
  }

  fun dismissDiagnostics() {
    _diagnosticsReport.value = null
  }

  class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return NexVpnViewModel(container) as T
    }
  }
}
