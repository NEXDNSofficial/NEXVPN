package com.example.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.NexElectricPurple
import com.example.ui.theme.NexNeonPurple
import com.example.ui.theme.NexSecondaryText
import com.example.ui.theme.NexViolet
import com.example.ui.theme.NexVpnLogo
import com.example.ui.theme.NexWhite
import com.example.ui.theme.nexString
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
  onSplashComplete: () -> Unit,
) {
  LaunchedEffect(Unit) {
    delay(1_150L)
    onSplashComplete()
  }

  val infinite = rememberInfiniteTransition(label = "splash_energy")
  val rippleScale by
    infinite.animateFloat(
      initialValue = 0.7f,
      targetValue = 1.25f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1400, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "splash_ripple",
    )

  Box(
    modifier = Modifier.fillMaxSize().testTag("splash_screen"),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.size(280.dp)) {
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                NexNeonPurple.copy(alpha = 0.36f),
                NexElectricPurple.copy(alpha = 0.14f),
                Color.Transparent,
              ),
          ),
        radius = (size.minDimension / 2f) * rippleScale,
      )
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      NexVpnLogo(
        modifier = Modifier.size(136.dp),
        animatedGlow = true,
      )
      Spacer(modifier = Modifier.height(20.dp))
      Text(
        text = nexString(R.string.app_name),
        style = MaterialTheme.typography.displayLarge,
        color = NexWhite,
        fontWeight = FontWeight.Bold,
      )
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = nexString(R.string.app_tagline),
        style = MaterialTheme.typography.bodyMedium,
        color = NexViolet.copy(alpha = 0.9f),
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "Liquid Glass VPN",
        style = MaterialTheme.typography.labelSmall,
        color = NexSecondaryText,
      )
    }
  }
}
