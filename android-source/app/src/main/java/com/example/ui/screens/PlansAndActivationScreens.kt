package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.model.AppLanguage
import com.example.core.model.PlanTier
import com.example.core.model.SubscriptionStatus
import com.example.core.model.SubscriptionTierCatalog
import com.example.core.security.DeviceIdentitySnapshot
import com.example.core.subscription.ActivationAttemptResult
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.NexError
import com.example.ui.theme.NexNeonPurple
import com.example.ui.theme.NexSecondaryText
import com.example.ui.theme.NexSuccess
import com.example.ui.theme.NexViolet
import com.example.ui.theme.NexWarning
import com.example.ui.theme.NexWhite
import com.example.ui.theme.nexString

@Composable
fun SubscriptionPlansScreen(
  catalog: List<SubscriptionTierCatalog>,
  currentSubscription: SubscriptionStatus,
  language: AppLanguage,
  onNavigateToActivation: () -> Unit,
) {
  val context = LocalContext.current
  val isPersian = language == AppLanguage.PERSIAN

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
        text = nexString(R.string.plans_title),
        style = MaterialTheme.typography.headlineMedium,
        color = NexWhite,
        fontWeight = FontWeight.Bold,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = nexString(R.string.plans_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = NexSecondaryText,
      )
      Spacer(modifier = Modifier.height(12.dp))

      // Active status summary
      LiquidGlassCard(
        glowAccent = NexSuccess,
        modifier = Modifier.fillMaxWidth().testTag("active_subscription_summary"),
      ) {
        Text(
          text = "${nexString(R.string.home_current_plan)}: ${currentSubscription.activePlan.displayName}",
          style = MaterialTheme.typography.titleMedium,
          color = NexWhite,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text =
            "${nexString(R.string.plans_expires_at)}: " +
              (currentSubscription.serverExpiresAtIso ?: nexString(R.string.plans_no_expiration)),
          style = MaterialTheme.typography.bodyMedium,
          color = NexSecondaryText,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
          onClick = onNavigateToActivation,
          colors = ButtonDefaults.buttonColors(containerColor = NexNeonPurple),
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("plans_go_to_activation_button"),
        ) {
          Icon(imageVector = Icons.Rounded.Key, contentDescription = null, tint = NexWhite)
          Spacer(modifier = Modifier.width(8.dp))
          Text(text = nexString(R.string.home_activate_cta), color = NexWhite)
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      catalog.forEach { item ->
        val accent =
          when (item.tier) {
            PlanTier.FREE_3G -> NexSecondaryText
            PlanTier.PREMIUM_4G -> NexNeonPurple
            PlanTier.ULTIMATE_5G -> NexViolet
          }
        LiquidGlassCard(
          glowAccent = accent,
          modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp).testTag("plan_card_${item.tier.name.lowercase()}"),
        ) {
          Text(
            text = item.tier.displayName,
            style = MaterialTheme.typography.titleLarge,
            color = NexWhite,
            fontWeight = FontWeight.Bold,
          )
          Spacer(modifier = Modifier.height(6.dp))
          val speedLine =
            when (item.tier) {
              PlanTier.FREE_3G -> nexString(R.string.plans_free_speed)
              PlanTier.PREMIUM_4G -> nexString(R.string.plans_premium_speed)
              PlanTier.ULTIMATE_5G -> nexString(R.string.plans_ultimate_speed)
            }
          Text(text = speedLine, style = MaterialTheme.typography.bodyMedium, color = NexViolet)

          if (item.isFreeForever) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = nexString(R.string.plans_free_price),
              style = MaterialTheme.typography.titleMedium,
              color = NexSuccess,
            )
            Text(
              text = "• ${nexString(R.string.plans_free_feature_1)}\n• ${nexString(R.string.plans_free_feature_2)}",
              style = MaterialTheme.typography.bodyMedium,
              color = NexSecondaryText,
            )
          } else {
            if (item.tier == PlanTier.ULTIMATE_5G) {
              Text(
                text = nexString(R.string.plans_ultimate_feature),
                style = MaterialTheme.typography.bodyMedium,
                color = NexSecondaryText,
              )
            }
            Spacer(modifier = Modifier.height(10.dp))
            item.prices.forEach { price ->
              val durationText =
                when (price.months) {
                  1 -> nexString(R.string.plans_duration_1m)
                  3 -> nexString(R.string.plans_duration_3m)
                  6 -> nexString(R.string.plans_duration_6m)
                  else -> nexString(R.string.plans_duration_12m)
                }
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(text = durationText, style = MaterialTheme.typography.bodyLarge, color = NexWhite)
                Text(
                  text = formatToman(price.priceToman, isPersian),
                  style = MaterialTheme.typography.bodyLarge,
                  color = NexSuccess,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Button(
              onClick = { openTelegramSupport(context) },
              colors = ButtonDefaults.buttonColors(containerColor = NexNeonPurple),
              modifier =
                Modifier
                  .fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .testTag("purchase_telegram_button_${item.tier.name.lowercase()}"),
            ) {
              Icon(imageVector = Icons.AutoMirrored.Rounded.Send, contentDescription = null, tint = NexWhite)
              Spacer(modifier = Modifier.width(8.dp))
              Text(text = nexString(R.string.plans_buy_telegram), color = NexWhite)
            }
          }
        }
      }

      LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
          text = nexString(R.string.plans_note_tier_names),
          style = MaterialTheme.typography.bodyMedium,
          color = NexSecondaryText,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = nexString(R.string.plans_payment_note),
          style = MaterialTheme.typography.bodyMedium,
          color = NexWarning,
        )
      }

      Spacer(modifier = Modifier.height(104.dp))
    }
  }
}

@Composable
fun ActivationCodeScreen(
  deviceIdentity: DeviceIdentitySnapshot?,
  activationResult: ActivationAttemptResult?,
  onSubmitCode: (String) -> Unit,
  onBack: () -> Unit,
) {
  var codeInput by rememberSaveable { mutableStateOf("") }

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
          modifier = Modifier.minimumInteractiveComponentSize().testTag("activation_back_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = nexString(R.string.legal_back),
            tint = NexWhite,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text = nexString(R.string.activation_title),
          style = MaterialTheme.typography.headlineMedium,
          color = NexWhite,
          fontWeight = FontWeight.Bold,
        )
      }

      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = nexString(R.string.activation_subtitle),
        style = MaterialTheme.typography.bodyMedium,
        color = NexSecondaryText,
      )
      Spacer(modifier = Modifier.height(16.dp))

      // Android Keystore P-256 Identity Card
      LiquidGlassCard(glowAccent = NexViolet, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(imageVector = Icons.Rounded.Fingerprint, contentDescription = null, tint = NexViolet)
          Spacer(modifier = Modifier.width(10.dp))
          Column {
            Text(
              text = nexString(R.string.activation_device_key_ready),
              style = MaterialTheme.typography.titleMedium,
              color = NexWhite,
            )
            Text(
              text =
                "${nexString(R.string.activation_device_fingerprint)}: " +
                  (deviceIdentity?.fingerprintShort ?: "..."),
              style = MaterialTheme.typography.bodyMedium,
              color = NexSecondaryText,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      // Code entry form
      LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
          value = codeInput,
          onValueChange = { codeInput = it },
          label = { Text(nexString(R.string.activation_input_label)) },
          placeholder = { Text(nexString(R.string.activation_input_hint)) },
          singleLine = true,
          modifier = Modifier.fillMaxWidth().testTag("activation_code_input"),
        )
        Spacer(modifier = Modifier.height(14.dp))
        Button(
          onClick = { onSubmitCode(codeInput) },
          colors = ButtonDefaults.buttonColors(containerColor = NexNeonPurple),
          modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("activation_submit_button"),
        ) {
          Icon(imageVector = Icons.Rounded.CheckCircle, contentDescription = null, tint = NexWhite)
          Spacer(modifier = Modifier.width(8.dp))
          Text(text = nexString(R.string.activation_submit), color = NexWhite)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(imageVector = Icons.Rounded.Shield, contentDescription = null, tint = NexSecondaryText)
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = nexString(R.string.activation_policy_note),
            style = MaterialTheme.typography.bodyMedium,
            color = NexSecondaryText,
          )
        }
      }

      if (activationResult != null) {
        Spacer(modifier = Modifier.height(14.dp))
        val (accent, msg) =
          when (activationResult) {
            ActivationAttemptResult.EmptyCode ->
              NexError to nexString(R.string.activation_empty_error)
            ActivationAttemptResult.DeviceIdentityUnavailable ->
              NexError to "Android Keystore P-256 identity unavailable on this environment."
            is ActivationAttemptResult.BackendVerificationRequired ->
              NexWarning to nexString(R.string.activation_backend_pending)
            is ActivationAttemptResult.Activated ->
              NexSuccess to "اشتراک با موفقیت فعال شد: " + activationResult.plan.displayName
            is ActivationAttemptResult.Failed ->
              NexError to activationResult.message
          }
        LiquidGlassCard(
          glowAccent = accent,
          modifier = Modifier.fillMaxWidth().testTag("activation_result_card"),
        ) {
          Text(text = msg, style = MaterialTheme.typography.bodyLarge, color = NexWhite)
        }
      }

      Spacer(modifier = Modifier.height(36.dp))
    }
  }
}
