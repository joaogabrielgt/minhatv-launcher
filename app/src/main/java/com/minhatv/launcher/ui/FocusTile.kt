package com.minhatv.launcher.ui

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp

/**
 * Card focável para controle remoto. A seleção é um contorno desenhado exatamente
 * sobre o formato do card (mesmo tamanho e cantos), com leve zoom e sombra.
 */
@Composable
fun FocusTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape,
    onLongClick: (() -> Unit)? = null,
    focusedScale: Float = 1.06f,
    background: Color = Palette.Glass,
    focusedBackground: Color = background,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    var longFired by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        if (focused) focusedScale else 1f,
        spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow), label = "scale",
    )
    val elevation by animateDpAsState(if (focused) 28.dp else 0.dp, label = "elev")
    val strokeAlpha by animateFloatAsState(if (focused) 1f else 0f, label = "stroke")

    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .shadow(elevation, shape, clip = false, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(if (focused) focusedBackground else background)
            .border(1.dp, Palette.Stroke, shape)
            .border(2.5.dp, Palette.FocusStroke.copy(alpha = strokeAlpha), shape)
            .onFocusChanged { focused = it.isFocused; if (!it.isFocused) { pressed = false; longFired = false } }
            .onPreviewKeyEvent { ev ->
                val isSelect = ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter
                if (!isSelect) return@onPreviewKeyEvent false
                when (ev.type) {
                    KeyEventType.KeyDown -> {
                        // Só conta o aperto que COMEÇOU neste card (repeatCount 0).
                        if (ev.nativeKeyEvent.repeatCount == 0) { pressed = true; longFired = false }
                        if (pressed && onLongClick != null && ev.nativeKeyEvent.repeatCount == 1 &&
                            ev.nativeKeyEvent.action == AndroidKeyEvent.ACTION_DOWN
                        ) { longFired = true; onLongClick() }
                    }
                    KeyEventType.KeyUp -> {
                        // Soltar o OK vindo de um aperto longo em outro card (ex.: ao abrir o menu) é ignorado.
                        if (pressed && !longFired) onClick()
                        pressed = false
                        longFired = false
                    }
                }
                true
            }
            .focusable(),
    ) { content(focused) }
}
