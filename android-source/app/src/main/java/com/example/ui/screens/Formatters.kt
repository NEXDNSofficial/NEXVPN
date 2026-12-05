package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.core.model.FixedSubscriptionCatalog
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale

fun formatBytes(bytes: Long): String {
  if (bytes < 1024L) return "$bytes B"
  val kb = bytes / 1024.0
  if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
  val mb = kb / 1024.0
  if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
  val gb = mb / 1024.0
  return String.format(Locale.US, "%.2f GB", gb)
}

fun formatSpeedPerSec(bytesPerSec: Long): String = "${formatBytes(bytesPerSec)}/s"

fun formatDurationSeconds(totalSeconds: Long): String {
  val safe = totalSeconds.coerceAtLeast(0L)
  val hours = safe / 3600L
  val minutes = (safe % 3600L) / 60L
  val seconds = safe % 60L
  return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
}

fun formatToman(amount: Long, isPersian: Boolean): String {
  val formatted = NumberFormat.getNumberInstance(Locale.US).format(amount)
  return if (isPersian) "$formatted تومان" else "$formatted Toman"
}

fun formatTimestamp(epochMs: Long): String {
  return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(epochMs))
}

fun openTelegramSupport(context: Context) {
  val intent =
    Intent(Intent.ACTION_VIEW, Uri.parse(FixedSubscriptionCatalog.TELEGRAM_SUPPORT_URL)).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  runCatching { context.startActivity(intent) }
}
