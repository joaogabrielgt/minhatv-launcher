package com.minhatv.launcher.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import com.minhatv.launcher.R
import androidx.tv.material3.darkColorScheme

object Palette {
    val Bg = Color(0xFF000000)
    val Glass = Color(0x14FFFFFF)          // superfícies "vidro" sobre o preto
    val GlassStrong = Color(0x1FFFFFFF)
    val Stroke = Color(0x14FFFFFF)
    val FocusStroke = Color(0xF2FFFFFF)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFF8E8E93)
    val TextTertiary = Color(0xFF5A5A60)
    val Warm = Color(0xFFFFD27A)           // destaque quente (timer ligado, modo noite)
    val Cool = Color(0xFF7FD4FF)           // destaque frio (interruptores ligados)
    // compat
    val Card = Glass
    val CardFocused = Color(0xFFF5F5F7)
    val Accent = Cool
}

@OptIn(ExperimentalTextApi::class)
private fun outfit(w: Int, fw: FontWeight) =
    Font(R.font.outfit, fw, variationSettings = FontVariation.Settings(FontVariation.weight(w)))

/** Outfit (Google Fonts, OFL) — fonte variável em res/font. */
val Outfit = FontFamily(
    outfit(300, FontWeight.Light), outfit(400, FontWeight.Normal), outfit(500, FontWeight.Medium),
    outfit(600, FontWeight.SemiBold), outfit(700, FontWeight.Bold),
)

@Composable
fun MinhaTVTheme(content: @Composable () -> Unit) {
    val base = Typography()
    MaterialTheme(
        typography = base.copy(bodyLarge = base.bodyLarge.copy(fontFamily = Outfit)),
        colorScheme = darkColorScheme(
            primary = Palette.TextPrimary,
            background = Palette.Bg,
            surface = Palette.Glass,
            onSurface = Palette.TextPrimary,
            onBackground = Palette.TextPrimary,
        ),
    ) {
        Box(Modifier.fillMaxSize()) {
            BlackGradientBackground()
            content()
        }
    }
}

/**
 * Degradê em tons de preto: grafite no canto superior esquerdo indo ao preto puro,
 * com um brilho muito sutil que se desloca devagar (2 gradientes por frame — barato).
 */
@Composable
private fun BlackGradientBackground() {
    val t = rememberInfiniteTransition(label = "bg")
    val p by t.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(60_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "p",
    )
    Canvas(Modifier.fillMaxSize()) {
        drawRect(
            Brush.linearGradient(
                colorStops = arrayOf(
                    0f to Color(0xFF1C1C21),
                    0.45f to Color(0xFF0B0B0D),
                    1f to Color(0xFF000000),
                ),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            )
        )
        drawRect(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.045f), Color.Transparent),
                center = Offset(size.width * (0.1f + 0.3f * p), size.height * (0.05f + 0.15f * p)),
                radius = size.maxDimension * 0.6f,
            )
        )
        // vinheta inferior para dar profundidade
        drawRect(
            Brush.verticalGradient(
                0.6f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.6f),
            )
        )
    }
}
