package com.minhatv.launcher.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Tempos das animações (ms). */
object Motion {
    /** Tela preta antes da saudação ao acordar: a TV leva um tempo para mostrar imagem depois do HDMI-CEC. */
    const val WAKE_HOLD_MS = 1_200
    const val SPLASH_MS = 1_500
    /** A tela inicial começa a entrar quando a saudação está saindo. */
    const val CASCADE_START_MS = 1_150
    const val CASCADE_MS = 950
    const val INTRO_MS = CASCADE_START_MS + CASCADE_MS
    const val LAUNCH_MS = 420
    const val RETURN_MS = 480
    const val GOODBYE_MS = 2_000
}

/** Progresso de [p] dentro do trecho [start]..[end], já suavizado (0..1). */
fun stage(p: Float, start: Float, end: Float): Float =
    FastOutSlowInEasing.transform(((p - start) / (end - start)).coerceIn(0f, 1f))

/** Entrada com fade + deslize vertical, lida a cada quadro sem recompor. */
fun Modifier.enter(progress: () -> Float, start: Float, end: Float, dy: Dp = 24.dp): Modifier = graphicsLayer {
    val t = stage(progress(), start, end)
    alpha = t
    translationY = dy.toPx() * (1f - t)
}

private val PT = Locale("pt", "BR")
private val Glow = Color(0xFF3A3F8C)

private fun greeting(): String = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
    in 5..11 -> "BOM DIA"; in 12..17 -> "BOA TARDE"; else -> "BOA NOITE"
}

/**
 * Saudação ao ligar: preto → brilho que se abre → saudação + relógio → tudo some com um leve zoom
 * revelando a tela de trás. [p] vai de 0 a 1.
 */
@Composable
fun WakeSplash(p: Float) {
    if (p >= 1f) return
    val now = Date()
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val out = 1f - stage(p, 0.62f, 1f)
            drawRect(Color.Black.copy(alpha = out))
            val open = stage(p, 0f, 0.55f)
            drawRect(
                Brush.radialGradient(
                    0f to Glow.copy(alpha = 0.85f * open * out), 0.45f to Glow.copy(alpha = 0.25f * open * out), 1f to Color.Transparent,
                    center = Offset(size.width / 2, size.height / 2),
                    radius = size.width * (0.15f + 0.55f * open),
                ),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.graphicsLayer {
                val a = stage(p, 0.12f, 0.34f) * (1f - stage(p, 0.6f, 0.82f))
                alpha = a
                translationY = 18.dp.toPx() * (1f - stage(p, 0.12f, 0.38f))
                val s = 1f + 0.08f * stage(p, 0.6f, 0.9f)
                scaleX = s; scaleY = s
            },
        ) {
            Text(greeting(), fontSize = 14.sp, letterSpacing = 6.sp, fontWeight = FontWeight.Medium, color = Palette.TextPrimary.copy(alpha = 0.75f))
            Text(SimpleDateFormat("HH:mm", PT).format(now), fontSize = 96.sp, fontWeight = FontWeight.ExtraLight, color = Palette.TextPrimary)
            Text(
                SimpleDateFormat("EEEE, d 'de' MMMM", PT).format(now).replaceFirstChar { it.uppercase() },
                fontSize = 16.sp, color = Palette.TextPrimary.copy(alpha = 0.6f),
            )
        }
    }
}

/**
 * Despedida ao desligar: a tela escurece, aparece "Até logo", e a imagem se fecha como uma TV de tubo
 * (duas cortinas pretas até sobrar uma linha clara, que encolhe até virar um ponto). [p] vai de 0 a 1.
 */
@Composable
fun Goodbye(p: Float) {
    if (p <= 0f) return
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height
            drawRect(Color.Black.copy(alpha = 0.7f * stage(p, 0f, 0.22f)))

            val close = stage(p, 0.55f, 0.78f)          // cortinas fechando
            if (close > 0f) {
                val gap = (h * (1f - close)).coerceAtLeast(3f)
                val top = (h - gap) / 2
                drawRect(Color.Black, size = Size(w, top))
                drawRect(Color.Black, topLeft = Offset(0f, top + gap), size = Size(w, h - top - gap))
                // a fresta vai clareando até virar uma linha branca
                val shrink = stage(p, 0.8f, 0.94f)       // linha encolhendo para o centro
                val lineW = w * (1f - shrink)
                val left = (w - lineW) / 2
                drawRect(Color.Black, size = Size(left, gap), topLeft = Offset(0f, top))
                drawRect(Color.Black, size = Size(left + 1f, gap), topLeft = Offset(left + lineW, top))
                val fade = 1f - stage(p, 0.94f, 1f)
                drawRect(Color.White.copy(alpha = 0.85f * close * fade), topLeft = Offset(left, top), size = Size(lineW, gap))
                drawRect(
                    Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.35f * close * fade), Color.Transparent),
                        center = Offset(w / 2, h / 2), radius = (lineW / 2).coerceAtLeast(24f),
                    ),
                )
            }
            if (p >= 1f) drawRect(Color.Black)
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                alpha = stage(p, 0.08f, 0.28f) * (1f - stage(p, 0.48f, 0.6f))
                translationY = -10.dp.toPx() * stage(p, 0.08f, 0.6f)
            },
        ) {
            Text("ATÉ LOGO", fontSize = 14.sp, letterSpacing = 6.sp, fontWeight = FontWeight.Medium, color = Palette.TextPrimary.copy(alpha = 0.75f))
            Text(SimpleDateFormat("HH:mm", PT).format(Date()), fontSize = 72.sp, fontWeight = FontWeight.ExtraLight, color = Palette.TextPrimary)
        }
    }
}

/** Aviso no canto superior direito ("TV desliga em 30 min", "A TV desliga em 0:45"). Nulo = escondido. */
@Composable
fun TopChip(text: String?, important: Boolean = false) {
    val last = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    if (text != null) last.value = text
    Box(Modifier.fillMaxSize().padding(top = 28.dp, end = 32.dp), contentAlignment = Alignment.TopEnd) {
        androidx.compose.animation.AnimatedVisibility(
            visible = text != null,
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { -it / 2 },
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { -it / 2 },
        ) {
            Text(
                last.value, fontSize = 17.sp, fontWeight = FontWeight.Medium,
                color = if (important) Color(0xFF111114) else Palette.TextPrimary,
                modifier = Modifier
                    .shadow(24.dp, RoundedCornerShape(50), clip = false)
                    .clip(RoundedCornerShape(50))
                    .background(if (important) Palette.Warm else Color(0xE62A2A30))
                    .padding(horizontal = 22.dp, vertical = 12.dp),
            )
        }
    }
}
