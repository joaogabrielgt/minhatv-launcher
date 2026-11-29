package com.minhatv.launcher.ui

import android.graphics.Bitmap
import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.minhatv.launcher.AppEntry
import com.minhatv.launcher.panel.timerLabel
import com.minhatv.launcher.settings.Settings
import com.minhatv.launcher.weather.Weather
import com.minhatv.launcher.weather.WeatherNow
import androidx.compose.runtime.collectAsState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val PT = Locale("pt", "BR")
private val BannerShape = RoundedCornerShape(14.dp)
private val BannerW = 192.dp
private val BannerH = 108.dp
private val RowPad = 12.dp
private val RowHeight = BannerH + RowPad * 2
private val RowPitch = RowHeight + 26.dp
private val Side = 56.dp

enum class NetworkKind { ETHERNET, WIFI, NONE }

/**
 * Tela inicial: relógio e atalhos no topo; nome do app focado em destaque; fileiras de apps
 * (favoritos e os demais). A fileira ativa fica numa "bandeja" escura e o fundo assume a cor do app focado.
 */
@Composable
fun HomeScreen(
    favorites: List<AppEntry>,
    others: List<AppEntry>,
    onOpen: (AppEntry) -> Unit,
    /** Momento em que o timer vai desligar a TV (nulo = sem timer). */
    tvOffAt: Long?,
    onPanel: () -> Unit,
    onPanelKey: () -> Unit,
    network: NetworkKind,
    onNetwork: () -> Unit,
    onSettings: () -> Unit,
    onAppMenu: (AppEntry) -> Unit = {},
    movingPackage: String? = null,
    menuFor: AppEntry? = null,
    menuActions: AppMenuActions? = null,
    onPower: (() -> Unit)? = null,
    /** Muda (1, 2, …) toda vez que a TV liga: toca a saudação e a entrada em cascata. */
    introKey: Int = 0,
    /** Muda toda vez que se volta de um app para cá. */
    returnKey: Int = 0,
    /** Muda toda vez que o botão Home é apertado: a seleção volta para o primeiro app. */
    homeKey: Int = 0,
) {
    val cfg by Settings.flow.collectAsState()
    val weather by Weather.now.collectAsState()
    var minuteTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(60_000L - System.currentTimeMillis() % 60_000L); minuteTick++ } }
    val nightLevel = remember(cfg, minuteTick) { if (cfg.isNight()) cfg.nightLevel else -1 }

    val tileBounds = remember { mutableStateMapOf<String, Rect>() }
    val firstFocus = remember { FocusRequester() }
    var current by remember { mutableStateOf<AppEntry?>(null) }
    var activeRow by remember { mutableIntStateOf(0) }
    LaunchedEffect(favorites.isNotEmpty() || others.isNotEmpty()) { runCatching { firstFocus.requestFocus() } }

    val shown = current ?: favorites.firstOrNull() ?: others.firstOrNull()
    val ambient = shown?.let { remember(it.packageName) { ambientColor(it) } } ?: NeutralAmbient

    val rows = buildList {
        if (favorites.isNotEmpty()) add(favorites)
        if (others.isNotEmpty()) add(others)
    }
    val shift by animateDpAsState(RowPitch * activeRow, tween(320), label = "shift")
    val rowStates = remember { List(2) { LazyListState() } }
    LaunchedEffect(homeKey) {
        if (homeKey > 0) {
            rowStates.forEach { runCatching { it.scrollToItem(0) } }
            withFrameNanos { }  // espera o primeiro card ser desenhado antes de focar
            runCatching { firstFocus.requestFocus() }
        }
    }

    // ---- animações ----
    val intro = remember { Animatable(if (introKey > 0) 0f else Motion.INTRO_MS.toFloat()) }
    LaunchedEffect(introKey) {
        if (introKey > 0) {
            intro.snapTo(0f)
            delay(Motion.WAKE_HOLD_MS.toLong())
            intro.animateTo(Motion.INTRO_MS.toFloat(), tween(Motion.INTRO_MS, easing = LinearEasing))
        }
    }
    val splashP = { (intro.value / Motion.SPLASH_MS).coerceIn(0f, 1f) }
    val homeP = { ((intro.value - Motion.CASCADE_START_MS) / Motion.CASCADE_MS).coerceIn(0f, 1f) }

    val back = remember { Animatable(1f) }
    val launch = remember { Animatable(0f) }
    var launching by remember { mutableStateOf<Pair<AppEntry, Rect>?>(null) }
    val launchingPkg = launching?.first?.packageName
    var launchingKey by remember { mutableStateOf("") }
    LaunchedEffect(returnKey) {
        if (returnKey > 0) {
            launching = null; launch.snapTo(0f)
            back.snapTo(0f)
            back.animateTo(1f, tween(Motion.RETURN_MS, easing = FastOutSlowInEasing))
        }
    }
    val scope = rememberCoroutineScope()
    val open: (AppEntry, String) -> Unit = open@{ app, tileKey ->
        val rect = tileBounds[tileKey]
        if (launching != null) return@open
        if (rect == null) { onOpen(app); return@open }
        launching = app to rect
        scope.launch {
            launch.snapTo(0f)
            launch.animateTo(1f, tween(Motion.LAUNCH_MS, easing = LinearEasing))
            onOpen(app)
            delay(1_500)  // segura a tela escura enquanto o app aparece por cima
            launching = null; launch.snapTo(0f)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
      Box(
        Modifier.fillMaxSize().graphicsLayer {
            // Abrir app: a tela avança na direção do card e escurece. Voltar: leve zoom de saída.
            val b = back.value
            val dive = stage(launch.value, 0.22f, 1f)
            alpha = (0.25f + 0.75f * b) * (1f - dive)
            val sc = (1.05f - 0.05f * b) * (1f + 0.14f * dive)
            scaleX = sc; scaleY = sc
            launching?.second?.let { r ->
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                    (r.center.x / size.width).coerceIn(0f, 1f), (r.center.y / size.height).coerceIn(0f, 1f),
                )
            }
        },
      ) {
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = stage(homeP(), 0f, 0.6f) }) { AmbientBackground(ambient) }

        Row(Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 34.dp), verticalAlignment = Alignment.Top) {
            Box(Modifier.enter(homeP, 0f, 0.45f)) { ClockHeader(if (cfg.weatherOn) weather else null) }
            Spacer(Modifier.weight(1f))
            Row(Modifier.padding(top = 22.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val timerText = if (tvOffAt == null) "Timer" else "Desliga em ${timerLabel(tvOffAt)}"
                fun pillIn(k: Int) = Modifier.enter(homeP, 0.08f + 0.06f * k, 0.5f + 0.06f * k, dy = (-14).dp)
                Box(pillIn(0)) { Pill(Icons.Rounded.Timer, timerText, iconTint = if (tvOffAt != null) Palette.Warm else null, onClick = onPanel, onLongClick = onPanelKey) }
                Box(pillIn(1)) {
                    Pill(
                        when (network) { NetworkKind.ETHERNET -> Icons.Rounded.SettingsEthernet; NetworkKind.WIFI -> Icons.Rounded.Wifi; NetworkKind.NONE -> Icons.Rounded.WifiOff },
                        when (network) { NetworkKind.ETHERNET -> "Ethernet"; NetworkKind.WIFI -> "Wi-Fi"; NetworkKind.NONE -> "Sem rede" },
                        onClick = onNetwork,
                    )
                }
                Box(pillIn(2)) { Pill(Icons.Rounded.Settings, "Configurações", onClick = onSettings) }
                if (onPower != null) Box(pillIn(3)) { Pill(Icons.Rounded.PowerSettingsNew, "Desligar", onClick = onPower) }
            }
        }

        // Nome do app em destaque
        val moving = movingPackage != null && shown?.packageName == movingPackage
        Column(Modifier.padding(start = Side, top = 214.dp).enter(homeP, 0.15f, 0.6f)) {
            Text(
                if (moving) "◀  ${shown?.label}  ▶" else shown?.label ?: "",
                fontSize = 40.sp, fontWeight = FontWeight.Normal, color = Palette.TextPrimary, maxLines = 1,
            )
        }
        if (moving) {
            Text(
                "MOVENDO  ·  OK PARA SOLTAR", fontSize = 11.sp, letterSpacing = 2.sp, color = Palette.TextSecondary,
                modifier = Modifier.padding(start = Side + 2.dp, top = 196.dp),
            )
        }

        // Fileiras: a ativa sobe para a posição da primeira; as de cima somem.
        Box(Modifier.fillMaxSize().padding(top = 276.dp)) {
            rows.forEachIndexed { i, apps ->
                val rowAlpha by animateFloatAsState(if (i < activeRow) 0f else 1f, tween(250), label = "rowAlpha")
                val trayAlpha by animateFloatAsState(if (i == activeRow) 1f else 0f, tween(250), label = "tray")
                val rowState = rowStates[i.coerceAtMost(rowStates.lastIndex)]
                if (i == 0) {
                    val movingIdx = apps.indexOfFirst { it.packageName == movingPackage }
                    LaunchedEffect(movingIdx) { if (movingPackage != null && movingIdx >= 0) rowState.animateScrollToItem((movingIdx - 1).coerceAtLeast(0)) }
                }
                Box(
                    Modifier
                        .offset(y = RowPitch * i - shift)
                        .enter(homeP, 0.2f + 0.1f * i, 0.65f + 0.1f * i, dy = 40.dp)
                        .alpha(rowAlpha)
                        .padding(horizontal = Side - RowPad)
                        .fillMaxWidth()
                        .height(RowHeight)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.Black.copy(alpha = 0.55f * trayAlpha))
                        .border(1.dp, Color.White.copy(alpha = 0.07f * trayAlpha), RoundedCornerShape(24.dp))
                        .onFocusChanged { if (it.hasFocus) activeRow = i },
                ) {
                    LazyRow(
                        state = rowState,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(RowPad),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(apps, key = { _, a -> a.packageName }) { j, app ->
                            BannerCard(
                                app,
                                (if (i == 0 && j == 0) Modifier.focusRequester(firstFocus) else Modifier)
                                    .enter(homeP, 0.25f + 0.1f * i + 0.045f * minOf(j, 7), 0.7f + 0.1f * i + 0.045f * minOf(j, 7), dy = 36.dp)
                                    .onGloballyPositioned { tileBounds[app.packageName] = it.boundsInRoot() }
                                    .then(
                                        if (app.packageName == launchingPkg) Modifier.graphicsLayer {
                                            // "clique": o card encolhe um pouco e volta
                                            val t = launch.value
                                            val press = stage(t, 0f, 0.14f) * (1f - stage(t, 0.14f, 0.34f))
                                            val sc = 1f - 0.07f * press
                                            scaleX = sc; scaleY = sc
                                        } else Modifier
                                    ),
                                onFocused = { current = app },
                                onClick = { launchingKey = app.packageName; open(app, app.packageName) },
                                onLongClick = { onAppMenu(app) },
                            )
                        }
                    }
                }
            }
        }

        if (menuFor != null && menuActions != null) {
            AppContextMenu(menuFor, tileBounds[menuFor.packageName], menuActions)
        }
        if (nightLevel >= 0) NightFilter(nightLevel)
      }

        if (introKey > 0) SplashLayer(splashP)
    }
}

/** Modo noite: escurece e deixa a luz mais quente (multiplica por um laranja). */
@Composable
private fun NightFilter(level: Int) {
    val dim = listOf(0.18f, 0.32f, 0.48f)[level.coerceIn(0, 2)]
    val warm = listOf(0.35f, 0.55f, 0.75f)[level.coerceIn(0, 2)]
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Color(0xFFFFA65C).copy(alpha = warm), blendMode = androidx.compose.ui.graphics.BlendMode.Multiply)
        drawRect(Color.Black.copy(alpha = dim))
    }
}

@Composable
private fun SplashLayer(p: () -> Float) = WakeSplash(p())

// ---------- Fundo com a cor do app ----------

private val NeutralAmbient = Color(0xFF2A2A36)
private val ambientCache = HashMap<String, Color>()

/** Cor dominante (a mais "viva") do banner/ícone, escurecida para servir de brilho de fundo. */
private fun ambientColor(app: AppEntry): Color = ambientCache.getOrPut(app.packageName) {
    runCatching {
        val d = (app.banner ?: app.icon).constantState?.newDrawable()?.mutate() ?: (app.banner ?: app.icon)
        val w = 32; val h = 18
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, w, h); d.draw(android.graphics.Canvas(bmp))
        var r = 0.0; var g = 0.0; var b = 0.0; var sum = 0.0
        val hsv = FloatArray(3)
        for (y in 0 until h) for (x in 0 until w) {
            val p = bmp.getPixel(x, y)
            if (android.graphics.Color.alpha(p) < 128) continue
            android.graphics.Color.colorToHSV(p, hsv)
            val wt = (hsv[1] * hsv[1] * hsv[2]).toDouble()
            r += android.graphics.Color.red(p) * wt; g += android.graphics.Color.green(p) * wt; b += android.graphics.Color.blue(p) * wt
            sum += wt
        }
        bmp.recycle()
        if (sum < 2.0) return@runCatching NeutralAmbient
        val avg = android.graphics.Color.rgb((r / sum).toInt(), (g / sum).toInt(), (b / sum).toInt())
        android.graphics.Color.colorToHSV(avg, hsv)
        Color.hsv(hsv[0], hsv[1].coerceIn(0.55f, 0.95f), 0.42f)
    }.getOrDefault(NeutralAmbient)
}

@Composable
private fun AmbientBackground(target: Color) {
    val c by animateColorAsState(target, tween(800), label = "ambient")
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Color(0xFF050506))
        drawRect(
            Brush.radialGradient(
                0f to c, 0.4f to c.copy(alpha = 0.55f), 1f to Color.Transparent,
                center = Offset(size.width * 0.3f, size.height * 0.34f),
                radius = size.width * 0.72f,
            )
        )
        drawRect(Brush.horizontalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.85f)))
        drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.6f)))
    }
}

// ---------- Cabeçalho ----------

@Composable
private fun ClockHeader(weather: WeatherNow?) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) {
        while (true) { now = Date(); delay(1_000L * (60 - (now.time / 1000 % 60))) }
    }
    val hour = Calendar.getInstance().apply { time = now }.get(Calendar.HOUR_OF_DAY)
    val greeting = when (hour) { in 5..11 -> "BOM DIA"; in 12..17 -> "BOA TARDE"; else -> "BOA NOITE" }
    Column {
        Text(greeting, fontSize = 11.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Medium, color = Palette.TextPrimary.copy(alpha = 0.7f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(SimpleDateFormat("HH:mm", PT).format(now), fontSize = 48.sp, fontWeight = FontWeight.Light, color = Palette.TextPrimary)
            Spacer(Modifier.width(20.dp))
            Box(Modifier.width(1.dp).height(30.dp).background(Color.White.copy(alpha = 0.2f)))
            Spacer(Modifier.width(20.dp))
            Text(
                SimpleDateFormat("EEEE   d MMMM", PT).format(now).uppercase(PT),
                fontSize = 13.sp, letterSpacing = 2.5.sp, color = Palette.TextPrimary.copy(alpha = 0.7f),
            )
            if (weather != null) {
                Spacer(Modifier.width(20.dp))
                Box(Modifier.width(1.dp).height(30.dp).background(Color.White.copy(alpha = 0.2f)))
                Spacer(Modifier.width(20.dp))
                Text("${weather.icon} %.0f°".format(weather.temp), fontSize = 24.sp, fontWeight = FontWeight.Light, color = Palette.TextPrimary)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("MÁX %.0f°".format(weather.max), fontSize = 10.sp, letterSpacing = 1.5.sp, color = Palette.TextPrimary.copy(alpha = 0.6f))
                    Text("MÍN %.0f°".format(weather.min), fontSize = 10.sp, letterSpacing = 1.5.sp, color = Palette.TextPrimary.copy(alpha = 0.6f))
                }
            }
        }
    }
}

/** Botão redondo só com ícone (vidro escuro; focado fica branco). O nome aparece embaixo enquanto está focado. */
@Composable
private fun Pill(icon: ImageVector, text: String, iconTint: Color? = null, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    var focused by remember { mutableStateOf(false) }
    val captionAlpha by animateFloatAsState(if (focused) 1f else 0f, tween(180), label = "caption")
    Box(contentAlignment = Alignment.TopCenter) {
        FocusTile(
            onClick = onClick, onLongClick = onLongClick, shape = CircleShape, focusedScale = 1.1f,
            background = Color(0x33FFFFFF), focusedBackground = Color(0xFFF5F5F7),
            modifier = Modifier.size(50.dp).onFocusChanged { focused = it.isFocused },
        ) { f ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(icon, text, tint = iconTint ?: if (f) Color(0xFF111114) else Palette.TextPrimary, modifier = Modifier.size(23.dp))
            }
        }
        // Legenda fora do layout (não empurra os vizinhos), centralizada sob o botão.
        Text(
            text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Palette.TextPrimary, maxLines = 1,
            modifier = Modifier
                .layout { m, c ->
                    val pl = m.measure(c.copy(minWidth = 0, maxWidth = Constraints.Infinity, minHeight = 0))
                    layout(0, 0) { pl.place(-pl.width / 2, 62.dp.roundToPx()) }
                }
                .alpha(captionAlpha),
        )
    }
}

// ---------- Cards ----------

@Composable
private fun BannerCard(
    app: AppEntry,
    modifier: Modifier = Modifier,
    badge: String? = null,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    FocusTile(
        onClick = onClick, onLongClick = onLongClick, shape = BannerShape, focusedScale = 1.07f,
        background = Color(0xFF1C1C21),
        modifier = modifier.size(BannerW, BannerH).onFocusChanged { if (it.isFocused) onFocused() },
    ) {
        if (app.banner != null) {
            Image(
                rememberDrawablePainter(app.banner), app.label,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Image(rememberDrawablePainter(app.icon), app.label, Modifier.size(46.dp))
                Spacer(Modifier.height(6.dp))
                Text(app.label, fontSize = 12.sp, color = Palette.TextSecondary, maxLines = 1, modifier = Modifier.padding(horizontal = 10.dp))
            }
        }
        if (badge != null) {
            Text(
                badge, fontSize = 9.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111114),
                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                    .background(Color(0xF2F5F5F7), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}

data class AppMenuActions(
    val isFavorite: Boolean,
    val onMove: () -> Unit,
    val onToggleFavorite: () -> Unit,
    val onInfo: () -> Unit,
    val onUninstall: () -> Unit,
    val onDismiss: () -> Unit,
)

/**
 * Menu de contexto: card de vidro com setinha apontando para o app, abaixo dele
 * (sobe se não couber). Foco preso no menu; Voltar fecha.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun AppContextMenu(app: AppEntry, anchor: Rect?, actions: AppMenuActions) {
    val first = remember { FocusRequester() }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(app.packageName) { shown = true; runCatching { first.requestFocus() } }
    val appear by animateFloatAsState(if (shown) 1f else 0f, tween(180), label = "appear")
    val density = LocalDensity.current
    val margin = with(density) { 12.dp.roundToPx() }
    val caretH = with(density) { 8.dp.roundToPx() }
    val cardShape = RoundedCornerShape(22.dp)

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f * appear))) {
        Layout(
            content = {
                // setinha
                Canvas(Modifier.size(18.dp, 8.dp)) {
                    val path = androidx.compose.ui.graphics.Path().apply {
                        moveTo(0f, size.height); lineTo(size.width / 2, 0f); lineTo(size.width, size.height); close()
                    }
                    drawPath(path, Color(0xF02C2C32))
                }
                // card
                Column(
                    Modifier
                        .width(286.dp)
                        .graphicsLayer {
                            alpha = appear
                            val sc = 0.94f + 0.06f * appear
                            scaleX = sc; scaleY = sc
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                        }
                        .shadow(36.dp, cardShape, clip = false, ambientColor = Color.Black, spotColor = Color.Black)
                        .clip(cardShape)
                        .background(Brush.verticalGradient(listOf(Color(0xF02C2C32), Color(0xF5161619))))
                        .border(1.dp, Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x0AFFFFFF))), cardShape)
                        .padding(10.dp)
                        // Voltar fecha o menu (tratado aqui antes da navegação de foco engolir a tecla)
                        .onPreviewKeyEvent { ev ->
                            if (ev.key == Key.Back || ev.key == Key.Escape) {
                                if (ev.type == KeyEventType.KeyUp) actions.onDismiss()
                                true
                            } else false
                        }
                        .focusGroup()
                        .focusProperties { exit = { FocusRequester.Cancel } },
                ) {
                    // cabeçalho: ícone + nome
                    Row(
                        Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Image(
                            rememberDrawablePainter(app.icon), null,
                            Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)),
                        )
                        Column {
                            Text(app.label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Palette.TextPrimary, maxLines = 1)
                            Text("Opções do app", fontSize = 12.sp, color = Palette.TextSecondary)
                        }
                    }
                    MenuDivider()
                    Spacer(Modifier.height(6.dp))
                    if (actions.isFavorite) {
                        MenuItem(Icons.Rounded.SwapHoriz, "Mover", Modifier.focusRequester(first), onClick = actions.onMove)
                        MenuItem(Icons.Rounded.StarBorder, "Remover dos favoritos", onClick = actions.onToggleFavorite)
                    } else {
                        MenuItem(Icons.Rounded.Star, "Adicionar aos favoritos", Modifier.focusRequester(first), onClick = actions.onToggleFavorite)
                    }
                    MenuItem(Icons.Rounded.Info, "Informações do app", onClick = actions.onInfo)
                    Spacer(Modifier.height(4.dp))
                    MenuDivider()
                    Spacer(Modifier.height(4.dp))
                    MenuItem(Icons.Rounded.DeleteOutline, "Desinstalar", danger = true, onClick = actions.onUninstall)
                }
            },
        ) { measurables, constraints ->
            val loose = constraints.copy(minWidth = 0, minHeight = 0)
            val caret = measurables[0].measure(loose)
            val card = measurables[1].measure(loose)
            layout(constraints.maxWidth, constraints.maxHeight) {
                val anchorCx = anchor?.center?.x?.toInt() ?: (constraints.maxWidth / 2)
                val below = anchor?.bottom?.toInt()?.plus(margin / 2) ?: ((constraints.maxHeight - card.height) / 2)
                val x = (anchorCx - card.width / 2).coerceIn(margin, constraints.maxWidth - card.width - margin)
                val fits = below + caretH + card.height <= constraints.maxHeight - margin
                val y = if (fits) below + caretH else constraints.maxHeight - card.height - margin
                if (fits) caret.place(anchorCx - caret.width / 2, y - caret.height + 1)
                card.place(x, y)
            }
        }
    }
}

@Composable
private fun MenuDivider() =
    Box(Modifier.fillMaxWidth().padding(horizontal = 8.dp).height(1.dp).background(Color(0x14FFFFFF)))

@Composable
private fun MenuItem(icon: ImageVector, label: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    val tint = if (danger) Color(0xFFFF6B6B) else Palette.TextPrimary
    FocusTile(
        onClick = onClick, shape = RoundedCornerShape(14.dp), focusedScale = 1f,
        background = Color.Transparent,
        focusedBackground = if (danger) Color(0x33FF6B6B) else Color(0x24FFFFFF),
        modifier = modifier.fillMaxWidth().height(46.dp),
    ) { focused ->
        Row(
            Modifier.fillMaxSize().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(30.dp).clip(CircleShape)
                    .background(if (danger) Color(0x26FF6B6B) else if (focused) Color(0x33FFFFFF) else Color(0x14FFFFFF)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = tint, modifier = Modifier.size(17.dp)) }
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = tint)
        }
    }
}
