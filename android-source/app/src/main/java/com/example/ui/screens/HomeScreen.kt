package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.ConnectionState
import com.example.core.model.ServerSelectionResult
import com.example.ui.NexVpnMainUiState
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.NexError
import com.example.ui.theme.NexNeonPurple
import com.example.ui.theme.NexSecondaryText
import com.example.ui.theme.NexSuccess
import com.example.ui.theme.NexViolet
import com.example.ui.theme.NexVpnLogo
import com.example.ui.theme.NexWarning
import com.example.ui.theme.NexWhite
import com.example.ui.theme.PurpleGlassEnergySphere
import com.example.ui.theme.nexString

@Composable
fun HomeScreen(
  uiState: NexVpnMainUiState,
  onSphereToggle: () -> Unit,
  onRefreshFeed: () -> Unit,
  onUpgradeClick: () -> Unit,
  onActivateClick: () -> Unit,
) {
  val runtime = uiState.vpnRuntime
  val stateLabel =
    when (runtime.connectionState) {
      ConnectionState.DISCONNECTED -> nexString(R.string.state_disconnected)
      ConnectionState.CONNECTING -> nexString(R.string.state_connecting)
      ConnectionState.CONNECTED -> nexString(R.string.state_connected)
      ConnectionState.RECONNECTING -> nexString(R.string.state_reconnecting)
      ConnectionState.DISCONNECTING -> nexString(R.string.state_disconnecting)
      ConnectionState.ERROR -> nexString(R.string.state_error)
    }
  val actionHint =
    if (runtime.connectionState == ConnectionState.CONNECTED ||
      runtime.connectionState == ConnectionState.CONNECTING
    ) {
      nexString(R.string.home_tap_to_disconnect)
    } else {
      nexString(R.string.home_tap_to_connect)
    }

  val selectedServerLabel =
    when (val sel = uiState.automaticSelection) {
      is ServerSelectionResult.Selected -> "${sel.server.label} (${sel.server.id})"
      ServerSelectionResult.NoFeedAvailable,
      ServerSelectionResult.NoHealthyEligibleServer ->
        runtime.selectedServer?.let { "${it.label} (${it.id})" }
          ?: nexString(R.string.home_no_verified_server)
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
    Column(
      modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      // Header bar
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          NexVpnLogo(modifier = Modifier.size(34.dp))
          Spacer(modifier = Modifier.width(10.dp))
          Text(
            text = nexString(R.string.app_name),
            style = MaterialTheme.typography.titleLarge,
            color = NexWhite,
            fontWeight = FontWeight.Bold,
          )
        }
        IconButton(
          onClick = onRefreshFeed,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_feed_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = nexString(R.string.home_refresh_feed),
            tint = NexViolet,
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Central Purple Glass Energy Sphere
      PurpleGlassEnergySphere(
        connectionState = runtime.connectionState,
        stateLabel = stateLabel,
        actionHint = actionHint,
        onClick = onSphereToggle,
      )

      // Error or pending infrastructure notice
      if (!runtime.errorMessage.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(12.dp))
        LiquidGlassCard(
          glowAccent = NexError,
          modifier = Modifier.fillMaxWidth().testTag("vpn_error_banner"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.WarningAmber,
              contentDescription = nexString(R.string.state_error),
              tint = NexError,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = runtime.errorMessage,
              style = MaterialTheme.typography.bodyMedium,
              color = NexWhite,
            )
          }
        }
      } else if (runtime.isAwaitingOperationalGateway) {
        Spacer(modifier = Modifier.height(12.dp))
        LiquidGlassCard(
          glowAccent = NexWarning,
          modifier = Modifier.fillMaxWidth().testTag("pending_gateway_notice"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Rounded.WarningAmber,
              contentDescription = null,
              tint = NexWarning,
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
              text = nexString(R.string.home_feed_pending_notice),
              style = MaterialTheme.typography.bodyMedium,
              color = NexSecondaryText,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Automatic selected server card (no country picker)
      LiquidGlassCard(modifier = Modifier.fillMaxWidth().testTag("selected_server_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.Dns,
            contentDescription = nexString(R.string.home_selected_server),
            tint = NexViolet,
          )
          Spacer(modifier = Modifier.width(12.dp))
          Column {
            Text(
              text = nexString(R.string.home_selected_server),
              style = MaterialTheme.typography.labelSmall,
              color = NexSecondaryText,
            )
            Text(
              text = selectedServerLabel,
              style = MaterialTheme.typography.titleMedium,
              color = NexWhite,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Real-time Speed & Duration Row
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        MetricGlassTile(
          icon = Icons.Rounded.ArrowDownward,
          label = nexString(R.string.home_download_speed),
          value = formatSpeedPerSec(runtime.trafficStats.downloadBytesPerSec),
          accent = NexSuccess,
          modifier = Modifier.weight(1f),
        )
        MetricGlassTile(
          icon = Icons.Rounded.ArrowUpward,
          label = nexString(R.string.home_upload_speed),
          value = formatSpeedPerSec(runtime.trafficStats.uploadBytesPerSec),
          accent = NexViolet,
          modifier = Modifier.weight(1f),
        )
        MetricGlassTile(
          icon = Icons.Rounded.Timer,
          label = nexString(R.string.home_duration),
          value = formatDurationSeconds(runtime.trafficStats.sessionDurationSeconds),
          accent = NexNeonPurple,
          modifier = Modifier.weight(1f),
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      // Subscription Status + Upgrade / Activate Shortcuts
      LiquidGlassCard(modifier = Modifier.fillMaxWidth().testTag("home_subscription_card")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Rounded.VerifiedUser,
            contentDescription = nexString(R.string.home_current_plan),
            tint = NexNeonPurple,
          )
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = nexString(R.string.home_current_plan),
              style = MaterialTheme.typography.labelSmall,
              color = NexSecondaryText,
            )
            Text(
              text = uiState.subscription.activePlan.displayName,
              style = MaterialTheme.typography.titleMedium,
              color = NexWhite,
              fontWeight = FontWeight.Bold,
            )
          }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Button(
            onClick = onUpgradeClick,
            colors = ButtonDefaults.buttonColors(containerColor = NexNeonPurple),
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("home_upgrade_button"),
          ) {
            Text(text = nexString(R.string.home_upgrade_cta), color = NexWhite)
          }
          OutlinedButton(
            onClick = onActivateClick,
            modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("home_activate_button"),
          ) {
            Icon(
              imageVector = Icons.Rounded.Key,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
              tint = NexViolet,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(text = nexString(R.string.home_activate_cta), color = NexWhite)
          }
        }
      }

      // Space for bottom glass bar
      Spacer(modifier = Modifier.height(104.dp))
    }
  }
}

@Composable
private fun MetricGlassTile(
  icon: ImageVector,
  label: String,
  value: String,
  accent: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  LiquidGlassCard(cornerRadius = 18.dp, glowAccent = accent, modifier = modifier) {
    Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = NexSecondaryText,
      maxLines = 1,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.titleMedium,
      color = NexWhite,
      fontWeight = FontWeight.SemiBold,
      maxLines = 1,
    )
  }
}
