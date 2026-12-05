package com.example.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.core.model.SubscriptionVerificationStatus
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.model.AppLanguage
import com.example.core.model.AppSettings
import com.example.core.model.GlassThemeStyle
import com.example.core.model.PlanTier
import com.example.core.model.SubscriptionStatus
import com.example.core.model.SubscriptionVerificationStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nexVpnDataStore: DataStore<Preferences> by
  preferencesDataStore(name = "nexvpn_preferences")

class PreferencesRepository(private val context: Context) {

  val settingsFlow: Flow<AppSettings> =
    context.nexVpnDataStore.data.map { prefs ->
      AppSettings(
        language =
          AppLanguage.entries.firstOrNull { it.code == prefs[KEY_LANGUAGE] }
            ?: AppLanguage.PERSIAN,
        themeStyle =
          prefs[KEY_THEME]?.let { runCatching { GlassThemeStyle.valueOf(it) }.getOrNull() }
            ?: GlassThemeStyle.OBSIDIAN_GLASS,
        autoConnect = prefs[KEY_AUTO_CONNECT] ?: false,
        autoReconnect = prefs[KEY_AUTO_RECONNECT] ?: true,
        notificationsEnabled = prefs[KEY_NOTIFICATIONS_ENABLED] ?: true,
        notifyOnConnect = prefs[KEY_NOTIFY_CONNECT] ?: true,
        notifyOnDisconnect = prefs[KEY_NOTIFY_DISCONNECT] ?: true,
        notifyOnError = prefs[KEY_NOTIFY_ERROR] ?: true,
        notifyOnExpiry = prefs[KEY_NOTIFY_EXPIRY] ?: true,
      )
    }

  val subscriptionStatusFlow: Flow<SubscriptionStatus> =
    context.nexVpnDataStore.data.map { prefs ->
      val plan =
        prefs[KEY_PLAN_TIER]?.let { runCatching { PlanTier.valueOf(it) }.getOrNull() }
          ?: PlanTier.FREE_3G
      val status =
        prefs[KEY_SUBSCRIPTION_STATUS]?.let {
          runCatching { SubscriptionVerificationStatus.valueOf(it) }.getOrNull()
        } ?: SubscriptionVerificationStatus.FREE_TIER_DEFAULT
      SubscriptionStatus(
        activePlan = plan,
        status = status,
        serverActivatedAtIso = prefs[KEY_ACTIVATED_AT_ISO],
        serverExpiresAtIso = prefs[KEY_EXPIRES_AT_ISO],
        isBoundToCurrentDevice = prefs[KEY_DEVICE_BOUND] ?: false,
      )
    }

  val feedLastSyncEpochMsFlow: Flow<Long> =
    context.nexVpnDataStore.data.map { prefs -> prefs[KEY_FEED_LAST_SYNC_MS] ?: 0L }

  suspend fun setLanguage(language: AppLanguage) {
    context.nexVpnDataStore.edit { it[KEY_LANGUAGE] = language.code }
  }

  suspend fun setThemeStyle(style: GlassThemeStyle) {
    context.nexVpnDataStore.edit { it[KEY_THEME] = style.name }
  }

  suspend fun setAutoConnect(enabled: Boolean) {
    context.nexVpnDataStore.edit { it[KEY_AUTO_CONNECT] = enabled }
  }

  suspend fun setAutoReconnect(enabled: Boolean) {
    context.nexVpnDataStore.edit { it[KEY_AUTO_RECONNECT] = enabled }
  }

  suspend fun setNotificationsEnabled(enabled: Boolean) {
    context.nexVpnDataStore.edit { it[KEY_NOTIFICATIONS_ENABLED] = enabled }
  }

  suspend fun recordFeedSyncTimestamp(epochMs: Long) {
    context.nexVpnDataStore.edit { it[KEY_FEED_LAST_SYNC_MS] = epochMs }
  }

  suspend fun saveVerifiedSubscription(plan: PlanTier, activatedAt: Long, expiresAt: Long) {\n    context.nexVpnDataStore.edit { prefs ->\n      prefs[KEY_PLAN_TIER] = plan.name\n      prefs[KEY_SUBSCRIPTION_STATUS] = SubscriptionVerificationStatus.VERIFIED_ACTIVE.name\n      prefs[KEY_ACTIVATED_AT_ISO] = java.time.Instant.ofEpochMilli(activatedAt).toString()\n      prefs[KEY_EXPIRES_AT_ISO] = java.time.Instant.ofEpochMilli(expiresAt).toString()\n      prefs[KEY_DEVICE_BOUND] = true\n    }\n  }\n\n  suspend fun clearDeviceSubscriptionBinding() {
    context.nexVpnDataStore.edit {
      it[KEY_PLAN_TIER] = PlanTier.FREE_3G.name
      it[KEY_SUBSCRIPTION_STATUS] = SubscriptionVerificationStatus.FREE_TIER_DEFAULT.name
      it.remove(KEY_ACTIVATED_AT_ISO)
      it.remove(KEY_EXPIRES_AT_ISO)
      it[KEY_DEVICE_BOUND] = false
    }
  }

  companion object {
    private val KEY_LANGUAGE = stringPreferencesKey("language")
    private val KEY_THEME = stringPreferencesKey("theme_style")
    private val KEY_AUTO_CONNECT = booleanPreferencesKey("auto_connect")
    private val KEY_AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
    private val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    private val KEY_NOTIFY_CONNECT = booleanPreferencesKey("notify_connect")
    private val KEY_NOTIFY_DISCONNECT = booleanPreferencesKey("notify_disconnect")
    private val KEY_NOTIFY_ERROR = booleanPreferencesKey("notify_error")
    private val KEY_NOTIFY_EXPIRY = booleanPreferencesKey("notify_expiry")
    private val KEY_PLAN_TIER = stringPreferencesKey("plan_tier")
    private val KEY_SUBSCRIPTION_STATUS = stringPreferencesKey("subscription_status")
    private val KEY_ACTIVATED_AT_ISO = stringPreferencesKey("activated_at_iso")
    private val KEY_EXPIRES_AT_ISO = stringPreferencesKey("expires_at_iso")
    private val KEY_DEVICE_BOUND = booleanPreferencesKey("device_bound")
    private val KEY_FEED_LAST_SYNC_MS = longPreferencesKey("feed_last_sync_ms")
  }
}
