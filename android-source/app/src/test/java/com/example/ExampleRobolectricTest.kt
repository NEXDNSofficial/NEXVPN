package com.example

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.AppLanguage
import com.example.ui.NexVpnViewModel
import com.example.ui.navigation.NexVpnAppRoot
import com.example.ui.navigation.NexVpnRoutes
import com.example.ui.theme.NexVpnTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun appNameAndPersianStringsAreConfigured() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("NEXVPN", context.getString(R.string.app_name))

    val faConfig =
      Configuration(context.resources.configuration).apply {
        setLocale(Locale.forLanguageTag("fa"))
      }
    val faContext = context.createConfigurationContext(faConfig)
    assertEquals("خانه", faContext.getString(R.string.nav_home))
  }

  @Test
  fun homeAndAllScreensNavigationRenderCleanly() {
    val app = ApplicationProvider.getApplicationContext<Application>() as NexVpnApplication
    val viewModel = NexVpnViewModel(app.container)

    composeTestRule.setContent {
      NexVpnTheme(language = AppLanguage.PERSIAN) {
        NexVpnAppRoot(
          viewModel = viewModel,
          startDestination = NexVpnRoutes.ROUTE_HOME,
        )
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("connect_sphere_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("selected_server_card").performScrollTo().assertIsDisplayed()

    // Navigate to Plans
    composeTestRule.onNodeWithTag("nav_plans_tab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("plan_card_free_3g").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("plan_card_premium_4g").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("plan_card_ultimate_5g").performScrollTo().assertIsDisplayed()

    // Navigate to Activation screen via Plans CTA
    composeTestRule.onNodeWithTag("plans_go_to_activation_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("activation_code_input").performScrollTo().performTextInput("NEX-TEST-1234")
    composeTestRule.onNodeWithTag("activation_submit_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("activation_result_card").performScrollTo().assertIsDisplayed()

    // Go back and navigate to Stats, History, Settings, Support, Privacy, Terms
    composeTestRule.onNodeWithTag("activation_back_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("nav_stats_tab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("stats_download_card").performScrollTo().assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_history_tab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("history_empty_card").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_settings_tab").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_kill_switch_card").performScrollTo().assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_support_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("support_telegram_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("support_back_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_privacy_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("legal_document_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("legal_back_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("settings_terms_button").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("legal_document_card").assertIsDisplayed()
  }
}
