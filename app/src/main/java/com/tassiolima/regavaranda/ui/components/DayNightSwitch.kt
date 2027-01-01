package com.tassiolima.regavaranda.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val DaySky = listOf(Color(0xFF3E8FD0), Color(0xFF9BD3F5))
private val NightSky = listOf(Color(0xFF0E1533), Color(0xFF2C3A6E))
private val Sun = Color(0xFFFFCB45)
private val SunLight = Color(0xFFFFE39A)
private val Moon = Color(0xFFD5DAE6)
private val MoonLight = Color(0xFFF3F5FA)
private val Crater = Color(0xFFA9B1C6)

/** x, y e raio das estrelas, em frações da altura. */
private val Stars = listOf(
    Triple(0.45f, 0.30f, 0.035f), Triple(0.80f, 0.62f, 0.028f), Triple(1.05f, 0.24f, 0.045f),
    Triple(0.50f, 0.74f, 0.022f), Triple(1.25f, 0.56f, 0.024f), Triple(0.76f, 0.20f, 0.018f)
)

/** x, y e raio das nuvens, em frações da altura, a partir da direita. */
private val Clouds = listOf(
    Triple(0.12f, 0.72f, 0.30f), Triple(0.48f, 0.86f, 0.26f), Triple(0.82f, 0.96f, 0.22f), Triple(1.14f, 1.04f, 0.20f)
)

/** x, y e raio das crateras, em frações do raio da lua. */
private val Craters = listOf(
    Triple(-0.32f, 0.12f, 0.26f), Triple(0.34f, -0.34f, 0.17f), Triple(0.30f, 0.42f, 0.20f)
)

/** Botão de tema: o sol desliza e vira lua enquanto o céu muda do dia para a noite. */
@Composable
fun DayNightSwitch(isNight: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val progress by animateFloatAsState(
        targetValue = if (isNight) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessLow),
        label = "dia e noite"
    )
    Canvas(
        modifier
            .size(width = 112.dp, height = 50.dp)
            .clip(CircleShape)
            .toggleable(
                value = isNight,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(),
                role = Role.Switch,
                onValueChange = onChange
            )
            .semantics { contentDescription = "Tema escuro" }
    ) {
        // A mola passa um pouco do ponto: bom para o deslize, mas cores e opacidade ficam em 0..1.
        val night = progress.coerceIn(0f, 1f)
        drawSky(night)
        drawStars(night)
        drawClouds(night)
        drawSunMoon(progress, night)
    }
}

private fun DrawScope.drawSky(night: Float) =
    drawRect(Brush.verticalGradient(DaySky.zip(NightSky) { day, dark -> lerp(day, dark, night) }))

private fun DrawScope.drawStars(night: Float) {
    val h = size.height
    Stars.forEach { (x, y, r) ->
        // Descem do alto enquanto aparecem.
        drawCircle(Color.White, radius = r * h, center = Offset(x * h, (y - (1f - night) * 0.6f) * h), alpha = night)
    }
}

private fun DrawScope.drawClouds(night: Float) {
    val h = size.height
    val sink = night * h
    Clouds.forEach { (x, y, r) ->
        drawCircle(Color.White, (r + 0.08f) * h, Offset(size.width - x * h, (y - 0.10f) * h + sink), alpha = 0.45f * (1f - night))
    }
    Clouds.forEach { (x, y, r) ->
        drawCircle(Color.White, r * h, Offset(size.width - x * h, y * h + sink), alpha = 1f - night)
    }
}

private fun DrawScope.drawSunMoon(progress: Float, night: Float) {
    val h = size.height
    val radius = h * 0.38f
    val margin = h * 0.5f
    val center = Offset(margin + (size.width - 2 * margin) * progress, h / 2)
    // Halo de luz em volta.
    drawCircle(Color.White, radius * 1.9f, center, alpha = 0.10f)
    drawCircle(Color.White, radius * 1.45f, center, alpha = 0.14f)
    drawCircle(
        Brush.radialGradient(
            listOf(lerp(SunLight, MoonLight, night), lerp(Sun, Moon, night)),
            center = center - Offset(radius * 0.35f, radius * 0.35f),
            radius = radius * 1.5f
        ),
        radius,
        center
    )
    // As crateras entram pela direita, como se a lua cobrisse o sol.
    val disc = Path().apply { addOval(Rect(center, radius)) }
    clipPath(disc) {
        Craters.forEach { (x, y, r) ->
            val slide = (1f - night) * 2f
            drawCircle(Crater, r * radius, center + Offset((x + slide) * radius, y * radius), alpha = night)
        }
    }
}
