package com.example.core.vpn

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.model.ConnectionState

class NexVpnNotificationManager(private val context: Context) {

  private val notificationManager: NotificationManager =
    context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

  fun ensureChannels() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val tunnelChannel =
        NotificationChannel(
          CHANNEL_TUNNEL_STATUS,
          context.getString(R.string.notif_channel_tunnel_name),
          NotificationManager.IMPORTANCE_LOW,
        )
          .apply {
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
          }
      val eventsChannel =
        NotificationChannel(
          CHANNEL_ACCOUNT_EVENTS,
          context.getString(R.string.notif_channel_events_name),
          NotificationManager.IMPORTANCE_DEFAULT,
        )
          .apply { lockscreenVisibility = Notification.VISIBILITY_PRIVATE }

      notificationManager.createNotificationChannel(tunnelChannel)
      notificationManager.createNotificationChannel(eventsChannel)
    }
  }

  fun buildForegroundNotification(state: ConnectionState, serverLabel: String?): Notification {
    ensureChannels()
    val launchIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        0,
        launchIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val stateLabel =
      when (state) {
        ConnectionState.CONNECTED -> context.getString(R.string.state_connected)
        ConnectionState.CONNECTING -> context.getString(R.string.state_connecting)
        ConnectionState.RECONNECTING -> context.getString(R.string.state_reconnecting)
        ConnectionState.DISCONNECTING -> context.getString(R.string.state_disconnecting)
        ConnectionState.ERROR -> context.getString(R.string.state_error)
        ConnectionState.DISCONNECTED -> context.getString(R.string.state_disconnected)
      }
    val body =
      if (!serverLabel.isNullOrBlank()) "$stateLabel • $serverLabel" else stateLabel

    return NotificationCompat.Builder(context, CHANNEL_TUNNEL_STATUS)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(context.getString(R.string.app_name))
      .setContentText(body)
      .setContentIntent(pendingIntent)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
      .build()
  }

  fun postEventNotification(
    notificationId: Int,
    title: String,
    message: String,
    notificationsEnabled: Boolean,
  ) {
    if (!notificationsEnabled) return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) return
    }
    ensureChannels()
    val notification =
      NotificationCompat.Builder(context, CHANNEL_ACCOUNT_EVENTS)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(message)
        .setAutoCancel(true)
        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        .build()
    notificationManager.notify(notificationId, notification)
  }

  companion object {
    const val CHANNEL_TUNNEL_STATUS = "nexvpn_tunnel_status"
    const val CHANNEL_ACCOUNT_EVENTS = "nexvpn_account_events"
    const val FOREGROUND_NOTIFICATION_ID = 1001
    const val EVENT_NOTIFICATION_ID = 1002
  }
}
