package com.example.core.vpn

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Build
import com.example.NexVpnApplication
import com.example.R
import com.example.core.model.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class NexVpnService : VpnService() {

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var connectivityManager: ConnectivityManager? = null
  private var networkCallback: ConnectivityManager.NetworkCallback? = null

  override fun onCreate() {
    super.onCreate()
    connectivityManager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    val app = application as NexVpnApplication
    val controller = app.container.vpnController
    val notifications = app.container.notificationManager

    val action = intent?.action
    val initiatedByApp = intent?.getBooleanExtra(EXTRA_INITIATED_BY_APP, false) == true

    if (action == ACTION_DISCONNECT) {
      serviceScope.launch {
        controller.disconnectFromService()
        stopForegroundCompat()
        stopSelf()
      }
      return START_NOT_STICKY
    }

    val notification =
      notifications.buildForegroundNotification(
        state = ConnectionState.CONNECTING,
        serverLabel = controller.uiState.value.selectedServer?.label,
      )
    startForegroundCompat(notification)

    registerNetworkMonitor(controller)

    serviceScope.launch {
      val started = controller.executeServiceConnect(this@NexVpnService, initiatedByApp)
      if (!started) {
        stopForegroundCompat()
        stopSelf()
      }
    }

    return START_STICKY
  }

  override fun onRevoke() {
    val app = application as? NexVpnApplication
    serviceScope.launch {
      app?.container?.vpnController?.handleSystemRevoke()
      stopForegroundCompat()
      stopSelf()
    }
    super.onRevoke()
  }

  override fun onDestroy() {
    unregisterNetworkMonitor()
    serviceScope.cancel()
    super.onDestroy()
  }

  private fun startForegroundCompat(notification: android.app.Notification) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startForeground(
        NexVpnNotificationManager.FOREGROUND_NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
      )
    } else {
      startForeground(NexVpnNotificationManager.FOREGROUND_NOTIFICATION_ID, notification)
    }
  }

  private fun stopForegroundCompat() {
    stopForeground(STOP_FOREGROUND_REMOVE)
  }

  private fun registerNetworkMonitor(controller: VpnController) {
    if (networkCallback != null) return
    val callback =
      object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
          serviceScope.launch { controller.onNetworkAvailabilityChanged(available = true) }
        }

        override fun onLost(network: Network) {
          serviceScope.launch { controller.onNetworkAvailabilityChanged(available = false) }
        }
      }
    networkCallback = callback
    val request =
      NetworkRequest.Builder()
        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        .build()
    runCatching { connectivityManager?.registerNetworkCallback(request, callback) }
  }

  private fun unregisterNetworkMonitor() {
    val cb = networkCallback ?: return
    runCatching { connectivityManager?.unregisterNetworkCallback(cb) }
    networkCallback = null
  }

  companion object {
    const val ACTION_CONNECT = "com.example.nexvpn.ACTION_CONNECT"
    const val ACTION_DISCONNECT = "com.example.nexvpn.ACTION_DISCONNECT"
    const val EXTRA_INITIATED_BY_APP = "extra_initiated_by_app"

    fun buildConnectIntent(context: Context): Intent {
      return Intent(context, NexVpnService::class.java).apply {
        action = ACTION_CONNECT
        putExtra(EXTRA_INITIATED_BY_APP, true)
      }
    }

    fun buildDisconnectIntent(context: Context): Intent {
      return Intent(context, NexVpnService::class.java).apply {
        action = ACTION_DISCONNECT
        putExtra(EXTRA_INITIATED_BY_APP, true)
      }
    }
  }
}
