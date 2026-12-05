package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.NexVpnViewModel
import com.example.ui.navigation.NexVpnAppRoot
import com.example.ui.theme.NexVpnTheme

class MainActivity : ComponentActivity() {

  private val viewModel: NexVpnViewModel by viewModels {
    NexVpnViewModel.Factory((application as NexVpnApplication).container)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
    )
    setContent {
      val uiState by viewModel.uiState.collectAsStateWithLifecycle()
      NexVpnTheme(
        language = uiState.settings.language,
        themeStyle = uiState.settings.themeStyle,
      ) {
        NexVpnAppRoot(viewModel = viewModel)
      }
    }
  }
}
