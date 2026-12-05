package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.AppLanguage
import com.example.core.model.GlassThemeStyle
import com.example.core.subscription.LogoutAttemptResult
import com.example.core.vpn.SystemDiagnosticsReport
import com.example.ui.NexVpnMainUiState
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.NexError
import com.example.ui.theme.NexNeonPurple
import com.example.ui.theme.NexSecondaryText
import com.example.ui.theme.NexViolet
import com.example.ui.theme.NexWhite
import com.example.ui.theme.nexString

@Composable
fun SettingsScreen(
  uiState: NexVpnMainUiState,
  diagnosticsReport: SystemDiagnosticsReport?,
  logoutMessage: LogoutAttemptResult?,
  onToggleAutoConnect: (Boolean) -> Unit,
  onToggleAutoReconnect: (Boolean) -> Unit,
  onToggleNotifications: (Boolean) -> Unit,
  onSwitchLanguage: (AppLanguage) -> Unit,
  onSwitchTheme: (GlassThemeStyle) -> Unit,
  onOpenDiagnostics: () -> Unit,
  onDismissDiagnostics: () -> Unit,
  onNavigateSupport: () -> Unit,
  onNavigatePrivacy: () -> Unit,
  onNavigateTerms: () -> Unit,
  onNavigateSubscription: () -> Unit,
  onRequestLogout: () -> Unit,
  onDismissLogoutFeedback: () -> Unit,
) {
  val context = LocalContext.current
  val settings = uiState.settings
  var showAboutDialog by remember { mutableStateOf(false) }

  val notificationPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      onToggleNotifications(granted)
    }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
      Text(
        text = nexString(R.string.settings_title),
        style = MaterialTheme.typography.headlineMedium,
        color = NexWhite,
        fontWeight = FontWeight.Bold,
      )
      Spacer(modifier = Modifier.height(14.dp))

      // Connection & notification toggles
      LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        SettingsSwitchRow(
          title = nexString(R.string.settings_auto_connect),
          checked = settings.autoConnect,
          testTag = "switch_auto_connect",
          onCheckedChange = onToggleAutoConnect,
        )
        Spacer(modifier = Modifier.height(8.dp))
        SettingsSwitchRow(
          title = nexString(R.string.settings_auto_reconnect),
          checked = settings.autoReconnect,
          testTag = "switch_auto_reconnect",
          onCheckedChange = onToggleAutoReconnect,
        )
        Spacer(modifier = Modifier.height(8.dp))
        SettingsSwitchRow(
          title = nexString(R.string.settings_notifications),
          checked = settings.notificationsEnabled,
          testTag = "switch_notifications",
          onCheckedChange = { wantEnable ->
            if (wantEnable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
              notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
              onToggleNotifications(wantEnable)
            }
          },
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      // System Kill Switch (opens real Android VPN settings instead of fake toggle)
      LiquidGlassCard(
        modifier = Modifier.fillMaxWidth().testTag("settings_kill_switch_card"),
        onClick = {
          runCatching {
            context.startActivity(
              Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
          }
        },
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(imageVector = Icons.Rounded.Lock, contentDescription = null, tint = NexViolet)
          Spacer(modifier = Modifier.width(12.dp))
          Column {
            Text(
              text = nexString(R.string.settings_kill_switch),
              style = MaterialTheme.typography.titleMedium,
              color = NexWhite,
            )
            Text(
              text = nexString(R.string.settings_kill_switch_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = NexSecondaryText,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Language & Theme
      LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        SettingsActionRow(
          icon = Icons.Rounded.Language,
          title = nexString(R.string.settings_language),
          subtitle = if (settings.language == AppLanguage.PERSIAN) "فارسی (RTL)" else "English (LTR)",
          testTag = "settings_language_button",
          onClick = {
            val next =
              if (settings.language == AppLanguage.PERSIAN) AppLanguage.ENGLISH
              else AppLanguage.PERSIAN
            onSwitchLanguage(next)
          },
        )
        Spacer(modifier = Modifier.height(12.dp))
        SettingsActionRow(
          icon = Icons.Rounded.Palette,
          title = nexString(R.string.settings_theme),
          subtitle =
            if (settings.themeStyle == GlassThemeStyle.OBSIDIAN_GLASS) "Obsidian Glass"
            else "Deep Navy Glass",
          testTag = "settings_theme_button",
          onClick = {
            val next =
              if (settings.themeStyle == GlassThemeStyle.OBSIDIAN_GLASS) {
                GlassThemeStyle.DEEP_NAVY_GLASS
              } else {
                GlassThemeStyle.OBSIDIAN_GLASS
              }
            onSwitchTheme(next)
          },
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Secondary screens & diagnostics
      LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        SettingsActionRow(
          icon = Icons.Rounded.VerifiedUser,
          title = nexString(R.string.settings_subscription_info),
          subtitle = uiState.subscription.activePlan.displayName,
          testTag = "settings_subscription_button",
          onClick = onNavigateSubscription,
        )
        Spacer(modifier = Modifier.height(12.dp))
        SettingsActionRow(
          icon = Icons.Rounded.BugReport,
          title = nexString(R.string.settings_diagnostics),
          subtitle = "Network • DNS • Device security",
          testTag = "settings_diagnostics_button",
          onClick = onOpenDiagnostics,
        )
        Spacer(modifier = Modifier.height(12.dp))
        SettingsActionRow(
          icon = Icons.AutoMirrored.Rounded.HelpOutline,
          title = nexString(R.string.settings_support),
          subtitle = "@ALRZNSB3",
          testTag = "settings_support_button",
          onClick = onNavigateSupport,
        )
        Spacer(modifier = Modifier.height(12.dp))
        SettingsActionRow(
          icon = Icons.Rounded.Security,
          title = nexString(R.string.settings_privacy),
          subtitle = null,
          testTag = "settings_privacy_button",
          onClick = onNavigatePrivacy,
        )
        Spacer(modifier = Modifier.height(12.dp))
        SettingsActionRow(
          icon = Icons.Rounded.Description,
          title = nexString(R.string.settings_terms),
          subtitle = null,
          testTag = "settings_terms_button",
          onClick = onNavigateTerms,
        )
        Spacer(modifier = Modifier.height(12.dp))
        SettingsActionRow(
          icon = Icons.Rounded.Info,
          title = nexString(R.string.settings_about),
          subtitle = "NEXVPN v1.0",
          testTag = "settings_about_button",
          onClick = { showAboutDialog = true },
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Logout & device release
      LiquidGlassCard(
        glowAccent = NexError,
        modifier = Modifier.fillMaxWidth().testTag("settings_logout_card"),
        onClick = onRequestLogout,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Logout,
            contentDescription = null,
            tint = NexError,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column {
            Text(
              text = nexString(R.string.settings_logout),
              style = MaterialTheme.typography.titleMedium,
              color = NexError,
            )
            Text(
              text = nexString(R.string.settings_logout_desc),
              style = MaterialTheme.typography.bodyMedium,
              color = NexSecondaryText,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(104.dp))
    }
  }

  if (diagnosticsReport != null) {
    AlertDialog(
      onDismissRequest = onDismissDiagnostics,
      title = { Text(nexString(R.string.settings_diagnostics_title)) },
      text = {
        Text(
          text =
            "Internet Validated: ${diagnosticsReport.hasActiveInternet}\n" +
              "Transport: ${diagnosticsReport.activeTransport}\n" +
              "DNS: ${diagnosticsReport.activeDnsServers.ifEmpty { listOf("None") }.joinToString()}\n" +
              "VPN Permission Granted: ${diagnosticsReport.vpnPermissionGranted}\n" +
              "Keystore P-256 Ready: ${diagnosticsReport.keystoreP256Ready}\n" +
              "Hardware-Backed Key: ${diagnosticsReport.hardwareBackedKeystore}\n" +
              "Device Key Fingerprint: ${diagnosticsReport.deviceFingerprint}\n" +
              "Worker DNS Resolved: ${diagnosticsReport.workerDnsResolved}\n" +
              "Worker DNS Lookup: ${diagnosticsReport.workerDnsLookupMs?.let { "${it} ms" } ?: "Failed / unavailable"}\n" +
              "VPN Protocol Core Enabled: ${diagnosticsReport.protocolCoreVerified}\n" +
              "Cached Server Records (not verified gateways): ${diagnosticsReport.cachedServerRecordCount}",
        )
      },
      confirmButton = {
        TextButton(onClick = onDismissDiagnostics) { Text(nexString(R.string.settings_close)) }
      },
    )
  }

  if (showAboutDialog) {
    AlertDialog(
      onDismissRequest = { showAboutDialog = false },
      title = { Text("NEXVPN") },
      text = { Text("NEXVPN Native Android Client\nVersion 1.0\nBackend: nexvpn.alirezacxs89.workers.dev") },
      confirmButton = {
        TextButton(onClick = { showAboutDialog = false }) { Text(nexString(R.string.settings_close)) }
      },
    )
  }

  if (logoutMessage != null) {
    val msg =
      when (logoutMessage) {
        is LogoutAttemptResult.BackendReleaseRequired ->
          "Server-side device release requires the verified Cloudflare Worker logout endpoint."
        is LogoutAttemptResult.Failed -> logoutMessage.message
        LogoutAttemptResult.ClearedLocally ->
          "از این دستگاه خارج شدید."
      }
    AlertDialog(
      onDismissRequest = onDismissLogoutFeedback,
      title = { Text(nexString(R.string.settings_logout)) },
      text = { Text(msg) },
      confirmButton = {
        TextButton(onClick = onDismissLogoutFeedback) { Text(nexString(R.string.settings_close)) }
      },
    )
  }
}

@Composable
private fun SettingsSwitchRow(
  title: String,
  checked: Boolean,
  testTag: String,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.bodyLarge,
      color = NexWhite,
      modifier = Modifier.weight(1f),
    )
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = Modifier.testTag(testTag),
    )
  }
}

@Composable
private fun SettingsActionRow(
  icon: ImageVector,
  title: String,
  subtitle: String?,
  testTag: String,
  onClick: () -> Unit,
) {
  TextButton(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag(testTag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(imageVector = icon, contentDescription = null, tint = NexViolet)
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge, color = NexWhite)
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = NexSecondaryText,
          )
        }
      }
    }
  }
}

@Composable
fun SupportScreen(onBack: () -> Unit) {
  val context = LocalContext.current
  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("support_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = nexString(R.string.legal_back),
            tint = NexWhite,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = nexString(R.string.support_title),
          style = MaterialTheme.typography.headlineMedium,
          color = NexWhite,
          fontWeight = FontWeight.Bold,
        )
      }
      Spacer(modifier = Modifier.height(16.dp))
      LiquidGlassCard(glowAccent = NexNeonPurple, modifier = Modifier.fillMaxWidth()) {
        Text(
          text = nexString(R.string.support_desc),
          style = MaterialTheme.typography.bodyLarge,
          color = NexWhite,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
          onClick = { openTelegramSupport(context) },
          colors = ButtonDefaults.buttonColors(containerColor = NexNeonPurple),
          modifier =
            Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("support_telegram_button"),
        ) {
          Icon(imageVector = Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = NexWhite)
          Spacer(modifier = Modifier.width(8.dp))
          Text(text = nexString(R.string.support_telegram_button), color = NexWhite)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
          text = nexString(R.string.support_no_prefill_note),
          style = MaterialTheme.typography.bodyMedium,
          color = NexSecondaryText,
        )
      }
    }
  }
}

@Composable
fun LegalDocumentScreen(
  title: String,
  isPrivacyPolicy: Boolean,
  language: AppLanguage,
  onBack: () -> Unit,
) {
  val body =
    if (isPrivacyPolicy) {
      if (language == AppLanguage.PERSIAN) {
        """
        ۱. هویت دستگاه و امنیت کلید:
        برنامه NEXVPN برای اجرای سیاست تک‌دستگاهی، یک جفت کلید غیرقابل‌استخراج P-256 در Android Keystore ایجاد می‌کند و تنها اثر انگشت و امضای چالش سمت سرور را برای احراز هویت ارسال می‌نماید.

        ۲. داده‌های عملیاتی و عدم ادعای خلاف واقع:
        برای اعتبارسنجی اشتراک، کنترل انقضا، جلوگیری از سوءاستفاده، سلامت سرورها و عیب‌یابی امنیتی، رویدادهای فنی ضروری ممکن است در سمت سرور ثبت شوند. NEXVPN بدون مستندات تاییدشده، ادعای «عدم ثبت کامل لاگ» یا «ناشناسی مطلق» مطرح نمی‌کند.

        ۳. نگهداری محلی:
        آمار ترافیک اندازه‌گیری‌شده توسط سیستم‌عامل و تاریخچه اتصال به‌صورت محلی در دستگاه شما ذخیره می‌شوند و کد فعال‌سازی به‌صورت متن ساده در اعلان‌ها یا صفحه قفل نمایش داده نمی‌شود.
        """.trimIndent()
      } else {
        """
        1. Device Identity & Key Security:
        To enforce single-device activation, NEXVPN generates a non-exportable P-256 keypair inside Android Keystore and sends only the public key identity and signed server challenge responses.

        2. Operational Telemetry & Honest Logging Disclosure:
        Essential security, subscription validation, abuse-prevention, and server-health records may be processed by the backend. NEXVPN does not claim zero logging or complete anonymity without verified infrastructure evidence.

        3. Local Storage & Notification Privacy:
        OS-measured session statistics and connection history are stored locally on your device. Activation codes and sensitive tokens are never displayed on lock-screen notifications.
        """.trimIndent()
      }
    } else {
      if (language == AppLanguage.PERSIAN) {
        """
        ۱. طرح‌های اشتراک و پرداخت:
        تعرفه‌های NEXVPN به‌صورت ثابت به تومان تعریف شده‌اند و پرداخت فقط به‌صورت کارت‌به‌کارت و با تایید دستی پشتیبانی رسمی تلگرام (@ALRZNSB3) انجام می‌شود.

        ۲. کد فعال‌سازی و سیاست تک‌دستگاهی:
        مدت اعتبار اشتراک از اولین فعال‌سازی موفق در سرور آغاز می‌شود و ملاک انقضا، ساعت سرور است. هر کد در هر لحظه تنها روی یک دستگاه فعال است و خروج از حساب، قفل دستگاه را بدون تغییر تاریخ انقضای اصلی آزاد می‌کند.

        ۳. محدودیت سرعت و دروازه‌ها:
        محدودیت سرعت طرح‌های NEX 3G FREE (۸۵۰ کیلوبایت بر ثانیه) و NEX 4G PREMIUM (۲ مگابایت بر ثانیه) توسط دروازه‌های عملیاتی سمت سرور اعمال می‌شوند.
        """.trimIndent()
      } else {
        """
        1. Subscription Plans & Manual Payment:
        NEXVPN subscription prices are fixed in Iranian Toman and processed strictly via manual card-to-card verification through official Telegram support (@ALRZNSB3).

        2. Activation & Single-Device Binding:
        Subscription duration begins upon the first server-verified activation using server time. Each code is active on one device at a time; logging out releases the device binding while preserving the original expiration date.

        3. Speed Enforcement:
        Tier caps for NEX 3G FREE (850 KB/s) and NEX 4G PREMIUM (2 MB/s) are enforced at the VPN exit gateway; NEX 5G ULTIMATE applies no artificial plan cap.
        """.trimIndent()
      }
    }

  Column(
    modifier =
      Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp, vertical = 14.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(
          onClick = onBack,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("legal_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = nexString(R.string.legal_back),
            tint = NexWhite,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = title,
          style = MaterialTheme.typography.headlineMedium,
          color = NexWhite,
          fontWeight = FontWeight.Bold,
        )
      }
      Spacer(modifier = Modifier.height(16.dp))
      LiquidGlassCard(modifier = Modifier.fillMaxWidth().testTag("legal_document_card")) {
        Text(text = body, style = MaterialTheme.typography.bodyLarge, color = NexWhite)
      }
      Spacer(modifier = Modifier.height(36.dp))
    }
  }
}
