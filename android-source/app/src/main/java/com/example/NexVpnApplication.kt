package com.example

import android.app.Application
import com.example.core.feed.ServerFeedRepository
import com.example.core.feed.ServerSelectionEngine
import com.example.core.security.AndroidKeystoreDeviceIdentityManager
import com.example.core.security.DeviceIdentityProvider
import com.example.core.security.SecureSubscriptionCodeStore
import com.example.core.network.WorkerApiClient
import com.example.core.storage.NexVpnDatabase
import com.example.core.storage.PreferencesRepository
import com.example.core.subscription.SubscriptionRepository
import com.example.core.vpn.GatewayVerificationPendingDriver
import com.example.core.vpn.NexVpnNotificationManager
import com.example.core.vpn.SystemDiagnosticsCollector
import com.example.core.vpn.TunnelDriver
import com.example.core.vpn.VpnController

class AppContainer(application: Application) {
  val database: NexVpnDatabase by lazy { NexVpnDatabase.getInstance(application) }
  val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(application) }
  val deviceIdentityProvider: DeviceIdentityProvider by lazy {
    AndroidKeystoreDeviceIdentityManager()
  }
  val secureSubscriptionCodeStore: SecureSubscriptionCodeStore by lazy {
    SecureSubscriptionCodeStore(application)
  }
  val workerApiClient: WorkerApiClient by lazy { WorkerApiClient(deviceIdentityProvider) }
  val serverSelectionEngine: ServerSelectionEngine by lazy { ServerSelectionEngine() }
  val serverFeedRepository: ServerFeedRepository by lazy {
    ServerFeedRepository(
      cachedServerDao = database.cachedServerDao(),
      preferencesRepository = preferencesRepository,
      workerApiClient = workerApiClient,
      codeStore = secureSubscriptionCodeStore,
      selectionEngine = serverSelectionEngine,
    )
  }
  val subscriptionRepository: SubscriptionRepository by lazy {
    SubscriptionRepository(
      preferencesRepository = preferencesRepository,
      deviceIdentityProvider = deviceIdentityProvider,
      workerApiClient = workerApiClient,
      codeStore = secureSubscriptionCodeStore,
    )
  }
  val notificationManager: NexVpnNotificationManager by lazy {
    NexVpnNotificationManager(application)
  }
  val tunnelDriver: TunnelDriver by lazy { GatewayVerificationPendingDriver() }
  val vpnController: VpnController by lazy {
    VpnController(
      context = application,
      tunnelDriver = tunnelDriver,
      feedRepository = serverFeedRepository,
      preferencesRepository = preferencesRepository,
      historyDao = database.connectionHistoryDao(),
      notificationManager = notificationManager,
    )
  }
  val diagnosticsCollector: SystemDiagnosticsCollector by lazy {
    SystemDiagnosticsCollector(
      context = application,
      deviceIdentityProvider = deviceIdentityProvider,
      tunnelDriver = tunnelDriver,
    )
  }
}

class NexVpnApplication : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    container.notificationManager.ensureChannels()
  }
}
