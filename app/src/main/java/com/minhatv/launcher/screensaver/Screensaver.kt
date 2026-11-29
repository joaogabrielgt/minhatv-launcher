package com.minhatv.launcher.screensaver

import android.service.dreams.DreamService
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import androidx.tv.material3.Text
import com.minhatv.launcher.settings.Settings
import com.minhatv.launcher.ui.MinhaTVTheme
import com.minhatv.launcher.ui.Palette
import com.minhatv.launcher.weather.Weather
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

/** Protetor de tela do MinhaTV (escolhido nas configurações do Android → Protetor de tela). */
class Screensaver : DreamService(), LifecycleOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        Settings.init(this)
        Weather.start()
        setContentView(ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@Screensaver)
            setViewTreeSavedStateRegistryOwner(this@Screensaver)
            setContent { MinhaTVTheme { SaverContent() } }
        })
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    override fun onDetachedFromWindow() {
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        super.onDetachedFromWindow()
    }

    override fun onDestroy() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }
}

private val PT = Locale("pt", "BR")

@Composable
private fun SaverContent() {
    val cfg by Settings.flow.collectAsState()
    val weather by Weather.now.collectAsState()
    var now by remember { mutableStateOf(Date()) }
    // Posição muda a cada minuto (evita marcar a tela), com fade entre uma e outra.
    var pos by remember { mutableStateOf(0.3f to 0.4f) }
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L - System.currentTimeMillis() % 60_000L)
            visible = false; delay(900)
            now = Date(); pos = Random.nextFloat() * 0.6f + 0.05f to Random.nextFloat() * 0.55f + 0.1f
            visible = true
        }
    }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(900), label = "saver")

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(
            Modifier
                .layout { m, c ->
                    val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
                    layout(c.maxWidth, c.maxHeight) {
                        val x = ((c.maxWidth - p.width) * pos.first / 0.65f).toInt().coerceIn(0, c.maxWidth - p.width)
                        val y = ((c.maxHeight - p.height) * pos.second / 0.65f).toInt().coerceIn(0, c.maxHeight - p.height)
                        p.place(x, y)
                    }
                }
                .alpha(alpha)
                .padding(24.dp),
        ) {
            Text(SimpleDateFormat("HH:mm", PT).format(now), fontSize = 120.sp, fontWeight = FontWeight.ExtraLight, color = Palette.TextPrimary.copy(alpha = 0.85f))
            Text(
                SimpleDateFormat("EEEE, d 'de' MMMM", PT).format(now).replaceFirstChar { it.uppercase() },
                fontSize = 22.sp, color = Palette.TextSecondary,
            )
            val w = weather
            if (cfg.saverWeather && w != null) {
                Text(
                    "${w.icon}  %.0f°  ·  ${w.label}  ·  máx %.0f°  mín %.0f°".format(w.temp, w.max, w.min),
                    fontSize = 20.sp, color = Palette.TextSecondary, modifier = Modifier.padding(top = 18.dp),
                )
            }
        }
    }
}
