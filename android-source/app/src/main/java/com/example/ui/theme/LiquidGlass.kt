package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.model.ConnectionState
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun LiquidGlassBackground(
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val bg = MaterialTheme.colorScheme.background
  val secondaryBg = MaterialTheme.colorScheme.surface
  val glowPrimary = MaterialTheme.colorScheme.primary
  val glowSecondary = MaterialTheme.colorScheme.secondary

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(bg, secondaryBg, bg),
          ),
        )
        .drawBehind {
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(glowPrimary.copy(alpha = 0.24f), Color.Transparent),
                center = Offset(size.width * 0.22f, size.height * 0.16f),
                radius = size.maxDimension * 0.45f,
              ),
            radius = size.maxDimension * 0.45f,
            center = Offset(size.width * 0.22f, size.height * 0.16f),
          )
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(glowSecondary.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(size.width * 0.85f, size.height * 0.72f),
                radius = size.maxDimension * 0.40f,
              ),
            radius = size.maxDimension * 0.40f,
            center = Offset(size.width * 0.85f, size.height * 0.72f),
          )
        },
  ) {
    content()
  }
}

@Composable
fun LiquidGlassCard(
  modifier: Modifier = Modifier,
  cornerRadius: Dp = 24.dp,
  glowAccent: Color = NexNeonPurple,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val shape = RoundedCornerShape(cornerRadius)
  val borderBrush =
    Brush.linearGradient(
      colors =
        listOf(
          NexWhite.copy(alpha = 0.24f),
          glowAccent.copy(alpha = 0.35f),
          NexWhite.copy(alpha = 0.08f),
        ),
    )

  val surfaceModifier =
    modifier
      .shadow(
        elevation = 16.dp,
        shape = shape,
        ambientColor = glowAccent.copy(alpha = 0.25f),
        spotColor = glowAccent.copy(alpha = 0.30f),
      )
      .clip(shape)
      .background(
        Brush.verticalGradient(
          colors =
            listOf(
              NexGlassSurface.copy(alpha = 0.82f),
              NexGlassSurfaceAlt.copy(alpha = 0.72f),
            ),
        ),
      )
      .border(width = 1.dp, brush = borderBrush, shape = shape)
      .let { base ->
        if (onClick != null) {
          base.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = glowAccent.copy(alpha = 0.25f)),
            role = Role.Button,
            onClick = onClick,
          )
        } else {
          base
        }
      }

  Column(modifier = surfaceModifier.padding(18.dp), content = content)
}

@Composable
fun NexVpnLogo(
  modifier: Modifier = Modifier,
  animatedGlow: Boolean = false,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "logo_glow")
  val pulse by
    infiniteTransition.animateFloat(
      initialValue = 0.75f,
      targetValue = 1.0f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1800, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "logo_pulse",
    )
  val glowAlpha = if (animatedGlow) pulse * 0.45f else 0.28f

  Canvas(modifier = modifier) {
    val w = size.width
    val h = size.height
    val center = Offset(w / 2f, h / 2f)

    // Outer ambient purple halo
    drawCircle(
      brush =
        Brush.radialGradient(
          colors = listOf(NexNeonPurple.copy(alpha = glowAlpha), Color.Transparent),
          center = center,
          radius = w * 0.56f,
        ),
      radius = w * 0.56f,
      center = center,
    )

    // Geometric faceted shield path
    val shield =
      Path().apply {
        moveTo(w * 0.50f, h * 0.08f)
        lineTo(w * 0.86f, h * 0.22f)
        lineTo(w * 0.80f, h * 0.65f)
        lineTo(w * 0.50f, h * 0.92f)
        lineTo(w * 0.20f, h * 0.65f)
        lineTo(w * 0.14f, h * 0.22f)
        close()
      }

    drawPath(
      path = shield,
      brush =
        Brush.linearGradient(
          colors = listOf(NexElectricPurple.copy(alpha = 0.45f), NexSecondaryBackground),
          start = Offset(0f, 0f),
          end = Offset(w, h),
        ),
    )
    drawPath(
      path = shield,
      brush =
        Brush.linearGradient(
          colors = listOf(NexViolet, NexNeonPurple, NexElectricPurple),
        ),
      style = Stroke(width = w * 0.045f, cap = StrokeCap.Round),
    )

    // Geometric 'N' crystal prism inside shield
    val prismN =
      Path().apply {
        moveTo(w * 0.32f, h * 0.68f)
        lineTo(w * 0.32f, h * 0.30f)
        lineTo(w * 0.43f, h * 0.30f)
        lineTo(w * 0.61f, h * 0.56f)
        lineTo(w * 0.61f, h * 0.30f)
        lineTo(w * 0.69f, h * 0.30f)
        lineTo(w * 0.69f, h * 0.68f)
        lineTo(w * 0.58f, h * 0.68f)
        lineTo(w * 0.40f, h * 0.42f)
        lineTo(w * 0.40f, h * 0.68f)
        close()
      }

    drawPath(
      path = prismN,
      brush =
        Brush.linearGradient(
          colors = listOf(NexWhite, NexViolet, NexNeonPurple),
          start = Offset(w * 0.3f, h * 0.25f),
          end = Offset(w * 0.7f, h * 0.75f),
        ),
    )
  }
}

@Composable
fun PurpleGlassEnergySphere(
  connectionState: ConnectionState,
  stateLabel: String,
  actionHint: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val accentColor by
    animateColorAsState(
      targetValue =
        when (connectionState) {
          ConnectionState.CONNECTED -> NexSuccess
          ConnectionState.CONNECTING,
          ConnectionState.RECONNECTING,
          ConnectionState.DISCONNECTING -> NexWarning
          ConnectionState.ERROR -> NexError
          ConnectionState.DISCONNECTED -> NexNeonPurple
        },
      animationSpec = tween(280),
      label = "sphere_accent",
    )

  val infinite = rememberInfiniteTransition(label = "sphere_energy")
  val orbitAngle by
    infinite.animateFloat(
      initialValue = 0f,
      targetValue = 360f,
      animationSpec =
        infiniteRepeatable(
          animation =
            tween(
              durationMillis =
                if (connectionState == ConnectionState.CONNECTING ||
                  connectionState == ConnectionState.RECONNECTING
                ) {
                  2200
                } else {
                  6500
                },
              easing = LinearEasing,
            ),
        ),
      label = "orbit_angle",
    )
  val pulse by
    infinite.animateFloat(
      initialValue = 0.92f,
      targetValue = 1.06f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(1700, easing = FastOutSlowInEasing),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "sphere_pulse",
    )

  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        Modifier
          .size(176.dp)
          .minimumInteractiveComponentSize()
          .testTag("connect_sphere_button")
          .clip(CircleShape)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(bounded = true, color = accentColor.copy(alpha = 0.45f)),
            role = Role.Button,
            onClick = onClick,
          ),
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val baseR = size.minDimension * 0.34f

        // Outer ambient aura
        drawCircle(
          brush =
            Brush.radialGradient(
              colors = listOf(accentColor.copy(alpha = 0.35f), Color.Transparent),
              center = c,
              radius = size.minDimension * 0.50f * pulse,
            ),
          radius = size.minDimension * 0.50f * pulse,
          center = c,
        )

        // Saturn-like orbital rings, slowly rotating around the planet.
        rotate(degrees = orbitAngle, pivot = c) {
          drawOval(
            color = accentColor.copy(alpha = 0.78f),
            topLeft = Offset(c.x - baseR * 1.72f, c.y - baseR * 0.58f),
            size = androidx.compose.ui.geometry.Size(baseR * 3.44f, baseR * 1.16f),
            style = Stroke(width = 3.dp.toPx()),
          )
          drawOval(
            color = NexWhite.copy(alpha = 0.30f),
            topLeft = Offset(c.x - baseR * 1.90f, c.y - baseR * 0.68f),
            size = androidx.compose.ui.geometry.Size(baseR * 3.80f, baseR * 1.36f),
            style = Stroke(width = 1.dp.toPx()),
          )
        }

        // Saturn planet body with a luminous atmospheric gradient.
        drawCircle(
          brush = Brush.radialGradient(
            colors = listOf(
              NexWhite.copy(alpha = 0.62f),
              accentColor.copy(alpha = 0.92f),
              NexElectricPurple.copy(alpha = 0.92f),
              NexBackground,
            ),
            center = Offset(c.x - baseR * 0.30f, c.y - baseR * 0.32f),
            radius = baseR * 1.50f,
          ),
          radius = baseR,
          center = c,
        )
        drawCircle(
          color = NexWhite.copy(alpha = 0.48f),
          radius = baseR,
          center = c,
          style = Stroke(width = 1.8.dp.toPx()),
        )

        // A small satellite travels along the rotating ring.
        val rad = Math.toRadians(orbitAngle.toDouble())
        val satellite = Offset(
          x = c.x + (baseR * 1.78f * cos(rad)).toFloat(),
          y = c.y + (baseR * 0.60f * sin(rad)).toFloat(),
        )
        drawCircle(color = accentColor, radius = 4.dp.toPx(), center = satellite)
      }

      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(
          imageVector = Icons.Rounded.PowerSettingsNew,
          contentDescription = actionHint,
          tint = NexWhite,
          modifier = Modifier.size(38.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = stateLabel,
          style = MaterialTheme.typography.labelLarge,
          color = NexWhite,
          fontWeight = FontWeight.Bold,
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = actionHint,
      style = MaterialTheme.typography.bodyMedium,
      color = NexSecondaryText,
    )
  }
}

data class GlassNavDestination(
  val route: String,
  val label: String,
  val icon: ImageVector,
  val testTag: String,
)

@Composable
fun LiquidGlassBottomBar(
  destinations: List<GlassNavDestination>,
  currentRoute: String?,
  onNavigate: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .navigationBarsPadding()
        .padding(horizontal = 14.dp, vertical = 10.dp),
  ) {
    Surface(
      shape = RoundedCornerShape(26.dp),
      color = NexGlassSurface.copy(alpha = 0.88f),
      border = BorderStroke(1.dp, NexGlassBorderHighlight.copy(alpha = 0.25f)),
      tonalElevation = 8.dp,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        destinations.forEach { dest ->
          val selected = currentRoute == dest.route
          val pillColor =
            if (selected) NexNeonPurple.copy(alpha = 0.28f) else Color.Transparent
          val contentColor = if (selected) NexWhite else NexSecondaryText

          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier =
              Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag(dest.testTag)
                .clip(RoundedCornerShape(18.dp))
                .background(pillColor)
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = ripple(color = NexNeonPurple.copy(alpha = 0.35f)),
                  role = Role.Tab,
                  onClick = { onNavigate(dest.route) },
                )
                .padding(vertical = 6.dp, horizontal = 4.dp),
          ) {
            Icon(
              imageVector = dest.icon,
              contentDescription = dest.label,
              tint = if (selected) NexViolet else contentColor,
              modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
              text = dest.label,
              style = MaterialTheme.typography.labelSmall,
              color = contentColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}
