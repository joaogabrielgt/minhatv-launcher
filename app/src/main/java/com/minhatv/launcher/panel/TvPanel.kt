package com.minhatv.launcher.panel

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.minhatv.launcher.ui.Palette
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

/**
 * Painel rápido da TV, controlado inteiramente por teclas (o serviço de acessibilidade repassa o direcional),
 * por isso não depende de foco de janela — funciona por cima de qualquer app.
 */
class TvPanelController(
    private val onClose: () -> Unit,
    /** Nulo quando o serviço de acessibilidade está desligado (sem ele o app não consegue desligar a TV). */
    private val onPowerOff: (() -> Unit)? = null,
) {
    enum class Row { TV_TIMER, POWER }

    val serviceOn get() = onPowerOff != null
    val rows = if (serviceOn) Row.entries else emptyList()
    val selected = mutableIntStateOf(0)

    fun onOpen() { selected.intValue = 0 }

    /** Recebe descidas e subidas de tecla. Retorna true se a tecla é do painel. */
    fun onKey(event: KeyEvent): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                if (down && event.repeatCount == 0) press()
            KeyEvent.KEYCODE_DPAD_UP -> if (down) selected.intValue = max(0, selected.intValue - 1)
            KeyEvent.KEYCODE_DPAD_DOWN -> if (down) selected.intValue = minOf(rows.lastIndex.coerceAtLeast(0), selected.intValue + 1)
            KeyEvent.KEYCODE_DPAD_LEFT -> if (down) adjust(-1)
            KeyEvent.KEYCODE_DPAD_RIGHT -> if (down) adjust(+1)
            KeyEvent.KEYCODE_BACK -> if (down) onClose()
            else -> return false
        }
        return true
    }

    private fun press() {
        when (rows.getOrNull(selected.intValue)) {
            Row.POWER -> onPowerOff?.invoke()
            Row.TV_TIMER -> adjust(+1)
            null -> onClose()
        }
    }

    /** Próximo degrau do timer a partir do tempo que falta (◀ diminui, ▶ aumenta). */
    private fun adjust(dir: Int) {
        if (rows.getOrNull(selected.intValue) != Row.TV_TIMER) return
        val steps = TvTimer.STEPS
        val remaining = TvTimer.offAt.value?.let { ((it - System.currentTimeMillis()) / 60_000L).toInt() } ?: 0
        val idx = steps.indexOfLast { it <= remaining }.coerceAtLeast(0)
        TvTimer.set(steps[(idx + dir).coerceIn(0, steps.lastIndex)])
    }
}

private val PanelShape = RoundedCornerShape(28.dp)
private val RowShape = RoundedCornerShape(16.dp)

@Composable
fun TvPanel(offAt: Long?, controller: TvPanelController) {
    Box(
        Modifier.fillMaxSize()
            .background(Brush.horizontalGradient(0f to Color.Transparent, 0.5f to Color(0x40000000), 1f to Color(0x80000000)))
            .padding(20.dp),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Column(
            Modifier
                .width(390.dp)
                .shadow(40.dp, PanelShape, clip = false, ambientColor = Color.Black, spotColor = Color.Black)
                .clip(PanelShape)
                .background(Brush.verticalGradient(listOf(Color(0xB82A2A30), Color(0xC7141417), Color(0xD10A0A0C))))
                .background(Brush.radialGradient(listOf(Color(0x1FFFFFFF), Color.Transparent), radius = 900f, center = androidx.compose.ui.geometry.Offset(0f, 0f)))
                .border(1.dp, Brush.verticalGradient(listOf(Color(0x40FFFFFF), Color(0x0DFFFFFF))), PanelShape)
                .padding(horizontal = 18.dp, vertical = 20.dp),
        ) {
            var now by remember { mutableStateOf(Date()) }
            LaunchedEffect(Unit) { while (true) { delay(1_000); now = Date() } }
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("TV", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = Palette.TextPrimary)
                    Text("Atalhos rápidos", fontSize = 12.sp, color = Palette.TextSecondary, maxLines = 1)
                }
                Text(
                    SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(now),
                    fontSize = 24.sp, fontWeight = FontWeight.Light, color = Palette.TextPrimary,
                )
            }
            Spacer(Modifier.height(14.dp))

            if (!controller.serviceOn) {
                Text(
                    "Para usar o timer e desligar a TV por aqui, ative \"MinhaTV — botões do controle\" em " +
                        "Configurações do Android → Acessibilidade.",
                    fontSize = 14.sp, color = Palette.TextSecondary, modifier = Modifier.padding(horizontal = 8.dp),
                )
            } else {
                SectionHeader("DESLIGAMENTO")
            }

            val sel = controller.selected.intValue
            controller.rows.forEachIndexed { i, row ->
                val selected = i == sel
                when (row) {
                    TvPanelController.Row.TV_TIMER ->
                        ValueRow(Icons.Rounded.Timer, "Desligar a TV em", timerLabel(offAt), selected = selected)
                    TvPanelController.Row.POWER ->
                        ValueRow(Icons.Rounded.PowerSettingsNew, "Desligar agora", "", selected = selected, arrows = false)
                }
                Spacer(Modifier.height(6.dp))
            }

            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                when (controller.rows.getOrNull(sel)) {
                    TvPanelController.Row.POWER -> { Hint("OK", "desliga a TV"); Spacer(Modifier.width(14.dp)) }
                    TvPanelController.Row.TV_TIMER -> { Hint("◀ ▶", "ajusta"); Spacer(Modifier.width(14.dp)) }
                    null -> Unit
                }
                Hint("Voltar", "fecha")
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String, top: Dp = 0.dp) {
    Text(
        text, fontSize = 11.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold,
        color = Palette.TextTertiary, modifier = Modifier.padding(start = 8.dp, top = top, bottom = 8.dp),
    )
}

@Composable
private fun rowModifier(selected: Boolean): Modifier {
    val bg by animateColorAsState(if (selected) Color(0x2EFFFFFF) else Color(0x14FFFFFF), label = "bg")
    val stroke by animateColorAsState(if (selected) Color(0xCCFFFFFF) else Color.Transparent, label = "stroke")
    return Modifier.fillMaxWidth().height(50.dp).clip(RowShape).background(bg).border(1.5.dp, stroke, RowShape)
        .padding(horizontal = 12.dp)
}

@Composable
private fun IconBubble(icon: ImageVector) {
    // Ícone desenhado (não emoji): nem toda TV tem os símbolos ⏱/⏻ na fonte do sistema.
    Box(
        Modifier.size(32.dp).clip(CircleShape).background(Color(0x14FFFFFF)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = Palette.TextSecondary, modifier = Modifier.size(18.dp)) }
}

@Composable
private fun ValueRow(icon: ImageVector, label: String, value: String, selected: Boolean, arrows: Boolean = true) {
    Row(rowModifier(selected), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        IconBubble(icon)
        Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Palette.TextPrimary, modifier = Modifier.weight(1f))
        Text("‹", fontSize = 18.sp, color = if (selected && arrows) Palette.TextPrimary else Color.Transparent)
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Palette.TextPrimary)
        Text("›", fontSize = 18.sp, color = if (selected && arrows) Palette.TextPrimary else Color.Transparent)
    }
}

@Composable
private fun Hint(key: String, action: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            key, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = Palette.TextSecondary,
            modifier = Modifier.clip(RoundedCornerShape(5.dp)).background(Color(0x14FFFFFF)).padding(horizontal = 5.dp, vertical = 1.dp),
        )
        Text(action, fontSize = 11.sp, color = Palette.TextTertiary)
    }
}

/** "Nunca", "25 min", "1h 30min". */
fun timerLabel(at: Long?): String {
    if (at == null) return "Nunca"
    val min = ((at - System.currentTimeMillis()) / 60_000L).toInt() + 1
    return if (min >= 60) "${min / 60}h${if (min % 60 > 0) " ${min % 60}min" else ""}" else "$min min"
}
