package com.example.ui.navigation

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.core.model.ConnectionState
import com.example.ui.NexVpnViewModel
import com.example.ui.screens.ActivationCodeScreen
import com.example.ui.screens.ConnectionHistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LegalDocumentScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StatisticsScreen
import com.example.ui.screens.SubscriptionPlansScreen
import com.example.ui.screens.SupportScreen
import com.example.ui.theme.GlassNavDestination
import com.example.ui.theme.LiquidGlassBackground
import com.example.ui.theme.LiquidGlassBottomBar
import com.example.ui.theme.NexGlassSurface
import com.example.ui.theme.NexSecondaryText
import com.example.ui.theme.NexViolet
import com.example.ui.theme.NexWhite
import com.example.ui.theme.nexString

object NexVpnRoutes {
  const val ROUTE_SPLASH = "splash"
  const val ROUTE_HOME = "home"
  const val ROUTE_PLANS = "plans"
  const val ROUTE_STATS = "stats"
  const val ROUTE_HISTORY = "history"
  const val ROUTE_SETTINGS = "settings"
  const val ROUTE_SUPPORT = "support"
  const val ROUTE_ACTIVATION = "activation"
  const val ROUTE_PRIVACY = "privacy"
  const val ROUTE_TERMS = "terms"
}

@Composable
fun NexVpnAppRoot(
  viewModel: NexVpnViewModel,
  startDestination: String = NexVpnRoutes.ROUTE_SPLASH,
) {
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val activationResult by viewModel.activationMessage.collectAsStateWithLifecycle()
  val logoutMessage by viewModel.logoutMessage.collectAsStateWithLifecycle()
  val diagnosticsReport by viewModel.diagnosticsReport.collectAsStateWithLifecycle()

  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route

  val vpnPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      if (result.resultCode == Activity.RESULT_OK) {
        viewModel.connectVpn()
      } else {
        viewModel.onVpnPermissionDenied()
      }
    }

  val primaryDestinations =
    listOf(
      GlassNavDestination(
        route = NexVpnRoutes.ROUTE_HOME,
        label = nexString(R.string.nav_home),
        icon = Icons.Rounded.Home,
        testTag = "nav_home_tab",
      ),
      GlassNavDestination(
        route = NexVpnRoutes.ROUTE_PLANS,
        label = nexString(R.string.nav_plans),
        icon = Icons.Rounded.WorkspacePremium,
        testTag = "nav_plans_tab",
      ),
      GlassNavDestination(
        route = NexVpnRoutes.ROUTE_STATS,
        label = nexString(R.string.nav_stats),
        icon = Icons.Rounded.QueryStats,
        testTag = "nav_stats_tab",
      ),
      GlassNavDestination(
        route = NexVpnRoutes.ROUTE_HISTORY,
        label = nexString(R.string.nav_history),
        icon = Icons.Rounded.History,
        testTag = "nav_history_tab",
      ),
      GlassNavDestination(
        route = NexVpnRoutes.ROUTE_SETTINGS,
        label = nexString(R.string.nav_settings),
        icon = Icons.Rounded.Settings,
        testTag = "nav_settings_tab",
      ),
    )

  val showPrimaryChrome =
    currentRoute in primaryDestinations.map { it.route }

  fun navigatePrimary(route: String) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  LiquidGlassBackground {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useRail = maxWidth >= 700.dp

      Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
          if (!useRail && showPrimaryChrome) {
            LiquidGlassBottomBar(
              destinations = primaryDestinations,
              currentRoute = currentRoute,
              onNavigate = ::navigatePrimary,
            )
          }
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          if (useRail && showPrimaryChrome) {
            NavigationRail(
              containerColor = NexGlassSurface.copy(alpha = 0.85f),
              modifier = Modifier.fillMaxHeight().testTag("adaptive_nav_rail"),
            ) {
              primaryDestinations.forEach { dest ->
                val selected = currentRoute == dest.route
                NavigationRailItem(
                  selected = selected,
                  onClick = { navigatePrimary(dest.route) },
                  icon = {
                    Icon(
                      imageVector = dest.icon,
                      contentDescription = dest.label,
                      tint = if (selected) NexViolet else NexSecondaryText,
                    )
                  },
                  label = {
                    Text(
                      text = dest.label,
                      color = if (selected) NexWhite else NexSecondaryText,
                    )
                  },
                  modifier = Modifier.testTag(dest.testTag),
                )
              }
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            NavHost(
              navController = navController,
              startDestination = startDestination,
            ) {
              composable(NexVpnRoutes.ROUTE_SPLASH) {
                SplashScreen(
                  onSplashComplete = {
                    navController.navigate(NexVpnRoutes.ROUTE_HOME) {
                      popUpTo(NexVpnRoutes.ROUTE_SPLASH) { inclusive = true }
                    }
                  },
                )
              }

              composable(NexVpnRoutes.ROUTE_HOME) {
                HomeScreen(
                  uiState = uiState,
                  onSphereToggle = {
                    val state = uiState.vpnRuntime.connectionState
                    if (state == ConnectionState.CONNECTED || state == ConnectionState.CONNECTING) {
                      viewModel.disconnectVpn()
                    } else {
                      val prepareIntent = viewModel.prepareVpnPermission()
                      if (prepareIntent != null) {
                        vpnPermissionLauncher.launch(prepareIntent)
                      } else {
                        viewModel.connectVpn()
                      }
                    }
                  },
                  onRefreshFeed = viewModel::refreshServerFeed,
                  onUpgradeClick = { navigatePrimary(NexVpnRoutes.ROUTE_PLANS) },
                  onActivateClick = { navController.navigate(NexVpnRoutes.ROUTE_ACTIVATION) },
                )
              }

              composable(NexVpnRoutes.ROUTE_PLANS) {
                SubscriptionPlansScreen(
                  catalog = viewModel.subscriptionCatalog,
                  currentSubscription = uiState.subscription,
                  language = uiState.settings.language,
                  onNavigateToActivation = { navController.navigate(NexVpnRoutes.ROUTE_ACTIVATION) },
                )
              }

              composable(NexVpnRoutes.ROUTE_STATS) {
                StatisticsScreen(aggregateStats = uiState.aggregateStats)
              }

              composable(NexVpnRoutes.ROUTE_HISTORY) {
                ConnectionHistoryScreen(
                  history = uiState.history,
                  onClearHistory = viewModel::clearHistory,
                )
              }

              composable(NexVpnRoutes.ROUTE_SETTINGS) {
                SettingsScreen(
                  uiState = uiState,
                  diagnosticsReport = diagnosticsReport,
                  logoutMessage = logoutMessage,
                  onToggleAutoConnect = viewModel::setAutoConnect,
                  onToggleAutoReconnect = viewModel::setAutoReconnect,
                  onToggleNotifications = viewModel::setNotificationsEnabled,
                  onSwitchLanguage = viewModel::setLanguage,
                  onSwitchTheme = viewModel::setThemeStyle,
                  onOpenDiagnostics = viewModel::runDiagnostics,
                  onDismissDiagnostics = viewModel::dismissDiagnostics,
                  onNavigateSupport = { navController.navigate(NexVpnRoutes.ROUTE_SUPPORT) },
                  onNavigatePrivacy = { navController.navigate(NexVpnRoutes.ROUTE_PRIVACY) },
                  onNavigateTerms = { navController.navigate(NexVpnRoutes.ROUTE_TERMS) },
                  onNavigateSubscription = { navigatePrimary(NexVpnRoutes.ROUTE_PLANS) },
                  onRequestLogout = viewModel::requestLogoutRelease,
                  onDismissLogoutFeedback = viewModel::clearLogoutFeedback,
                )
              }

              composable(NexVpnRoutes.ROUTE_SUPPORT) {
                SupportScreen(onBack = { navController.popBackStack() })
              }

              composable(NexVpnRoutes.ROUTE_ACTIVATION) {
                ActivationCodeScreen(
                  deviceIdentity = uiState.deviceIdentity,
                  activationResult = activationResult,
                  onSubmitCode = viewModel::submitActivationCode,
                  onBack = {
                    viewModel.clearActivationFeedback()
                    navController.popBackStack()
                  },
                )
              }

              composable(NexVpnRoutes.ROUTE_PRIVACY) {
                LegalDocumentScreen(
                  title = nexString(R.string.privacy_title),
                  isPrivacyPolicy = true,
                  language = uiState.settings.language,
                  onBack = { navController.popBackStack() },
                )
              }

              composable(NexVpnRoutes.ROUTE_TERMS) {
                LegalDocumentScreen(
                  title = nexString(R.string.terms_title),
                  isPrivacyPolicy = false,
                  language = uiState.settings.language,
                  onBack = { navController.popBackStack() },
                )
              }
            }
          }
        }
      }
    }
  }
}
