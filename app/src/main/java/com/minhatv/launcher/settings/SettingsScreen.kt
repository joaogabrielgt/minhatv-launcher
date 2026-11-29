package com.minhatv.launcher.settings

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsRemote
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.minhatv.launcher.AppEntry
import com.minhatv.launcher.automation.Automation
import com.minhatv.launcher.remote.PhoneServer
import com.minhatv.launcher.remote.TvRemote
import com.minhatv.launcher.ui.FocusTile
import com.minhatv.launcher.ui.Palette
import com.minhatv.launcher.weather.Place
import com.minhatv.launcher.weather.Weather
import kotlinx.coroutines.launch

// ---------- Modelo das linhas ----------

private sealed interface Item
private data class Header(val text: String) : Item
/** ◀ ▶ trocam o valor (OK também avança). */
private data class Choice(val label: String, val value: String, val hint: String? = null, val step: (Int) -> Unit) : Item
private data class Toggle(val label: String, val on: Boolean, val hint: String? = null, val set: (Boolean) -> Unit) : Item
private data class Action(val label: String, val value: String = "", val hint: String? = null, val run: () -> Unit) : Item
private data class Info(val label: String, val value: String) : Item
private data class Qr(val text: String, val caption: String) : Item
/** Atalho do controle: OK escolhe o botão, ◀ remove. */
private data class KeyRow(val label: String, val value: String, val hint: String, val capture: () -> Unit, val clear: () -> Unit) : Item

private data class Section(val title: String, val icon: ImageVector)

private val SECTIONS = listOf(
    Section("Botões do controle", Icons.Rounded.SettingsRemote),
    Section("TV e despertador", Icons.Rounded.Tv),
    Section("Tela inicial", Icons.Rounded.Home),
    Section("Protetor de tela", Icons.Rounded.Bedtime),
    Section("Controle pelo celular", Icons.Rounded.PhoneAndroid),
    Section("Sistema", Icons.Rounded.Settings),
)

/** Avança/volta numa lista, dando a volta nas pontas. */
private fun <T> List<T>.step(cur: T, dir: Int): T = this[(indexOf(cur).coerceAtLeast(0) + dir).mod(size)]

private fun timeStep(m: Int, dir: Int) = (m + dir * 15).mod(24 * 60)

private fun minLabel(m: Int) = when {
    m <= 0 -> "Nunca"
    m < 60 -> "$m min"
    m % 60 == 0 -> "${m / 60} h"
    else -> "${m / 60}h${"%02d".format(m % 60)}"
}

@Composable
fun SettingsScreen(
    apps: List<AppEntry>,
    onCaptureKey: (KeyAction) -> Unit,
    onAndroidSettings: () -> Unit,
    onNetwork: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val cfg by Settings.flow.collectAsState()
    val remote by TvRemote.state.collectAsState()
    var section by remember { mutableIntStateOf(0) }
    var cityDialog by remember { mutableStateOf(false) }
    val sectionFocus = remember { List(SECTIONS.size) { FocusRequester() } }
    val firstRow = remember { FocusRequester() }
    var inRows by remember { mutableStateOf(false) }
    // Âncora invisível à direita: segura o foco enquanto a lista é trocada (senão o Android joga o foco
    // no primeiro item da tela — "Botões do controle" — e a seção muda). Só aceita foco nesses momentos.
    val anchor = remember { FocusRequester() }
    val anchorOn = remember { BooleanArray(1) }
    fun swapList(change: () -> Unit) {
        anchorOn[0] = true
        runCatching { anchor.requestFocus() }
        change()
    }

    LaunchedEffect(Unit) { runCatching { sectionFocus[0].requestFocus() } }
    // Ao abrir "Controle pelo celular", descobre o modo atual do controle remoto.
    LaunchedEffect(section) { if (SECTIONS[section].title == "Controle pelo celular") TvRemote.connectNow() }
    // Ao fechar o diálogo da cidade a linha focada some: foca a primeira da lista.
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(cityDialog) {
        if (!opened) { opened = true; return@LaunchedEffect }
        if (cityDialog) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        runCatching { firstRow.requestFocus() }
        anchorOn[0] = false
    }

    BackHandler {
        when {
            cityDialog -> swapList { cityDialog = false }
            inRows -> runCatching { sectionFocus[section].requestFocus() }
            else -> onBack()
        }
    }

    val items: List<Item> = remember(cfg, section, apps, remote) {
        when (section) {
            0 -> remoteItems(cfg, onCaptureKey)
            1 -> tvItems(context, cfg, apps)
            2 -> homeItems(cfg) { cityDialog = true }
            3 -> saverItems(context, cfg)
            4 -> phoneItems(context, cfg, remote)
            else -> systemItems(onAndroidSettings, onNetwork)
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF0B0B0E))) {
        Row(Modifier.fillMaxSize().padding(horizontal = 56.dp, vertical = 40.dp)) {
            // Menu à esquerda
            Column(Modifier.width(300.dp).fillMaxHeight()) {
                Text("Ajustes", fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = Palette.TextPrimary)
                Text("MinhaTV", fontSize = 13.sp, color = Palette.TextSecondary, modifier = Modifier.padding(bottom = 22.dp))
                SECTIONS.forEachIndexed { i, s ->
                    FocusTile(
                        onClick = { runCatching { firstRow.requestFocus() } },
                        shape = RoundedCornerShape(14.dp), focusedScale = 1.02f,
                        background = if (i == section) Color(0x1FFFFFFF) else Color.Transparent,
                        focusedBackground = Color(0xFFF5F5F7),
                        modifier = Modifier.fillMaxWidth().height(46.dp).padding(vertical = 2.dp)
                            .focusRequester(sectionFocus[i])
                            .onFocusChanged { if (it.isFocused) { section = i; inRows = false } },
                    ) { focused ->
                        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            val fg = if (focused) Color(0xFF111114) else Palette.TextPrimary
                            Icon(s.icon, null, tint = fg, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(s.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = fg)
                        }
                    }
                }
            }
            Spacer(Modifier.width(40.dp))
            // Opções à direita
            Column(Modifier.weight(1f).fillMaxHeight()) {
                val title = SECTIONS[section].title
                Text(title, fontSize = 24.sp, fontWeight = FontWeight.Medium, color = Palette.TextPrimary, modifier = Modifier.padding(top = 8.dp, bottom = 16.dp))
                Box(
                    Modifier.size(1.dp).focusRequester(anchor)
                        .focusProperties { canFocus = anchorOn[0] }
                        .focusable()
                )
                LazyColumn(
                    Modifier.fillMaxSize().onFocusChanged { inRows = it.hasFocus },
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val firstIdx = items.indexOfFirst { it !is Header }
                    // Chaves pelo nome da linha (não pela posição): mudar um valor que mostra/esconde linhas não perde o foco.
                    val seen = HashMap<String, Int>()
                    val keys = items.map { item ->
                        val base = "$section|${item::class.simpleName}|${labelOf(item)}"
                        val n = seen.merge(base, 1, Int::plus)!!
                        if (n == 1) base else "$base#$n"
                    }
                    itemsIndexed(items, key = { i, _ -> keys[i] }) { i, item ->
                        ItemRow(item, if (i == firstIdx) Modifier.focusRequester(firstRow) else Modifier)
                    }
                }
            }
        }
        if (cityDialog) CityDialog(onClose = { swapList { cityDialog = false } })
    }
}

// ---------- Linhas ----------

private fun labelOf(i: Item) = when (i) {
    is Header -> i.text; is Choice -> i.label; is Toggle -> i.label; is Action -> i.label; is Info -> i.label; is Qr -> "qr"; is KeyRow -> i.label
}

/** Gera o QR code como imagem (módulos pretos sobre branco, com margem). */
private fun qrBitmap(text: String, size: Int = 512): androidx.compose.ui.graphics.ImageBitmap {
    val m = com.google.zxing.qrcode.QRCodeWriter().encode(
        text, com.google.zxing.BarcodeFormat.QR_CODE, size, size,
        mapOf(com.google.zxing.EncodeHintType.MARGIN to 2),
    )
    val px = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return android.graphics.Bitmap.createBitmap(px, m.width, m.height, android.graphics.Bitmap.Config.ARGB_8888)
        .asImageBitmap()
}

@Composable
private fun QrRow(item: Qr, modifier: Modifier) {
    val img = remember(item.text) { qrBitmap(item.text) }
    FocusTile(
        onClick = {}, shape = RoundedCornerShape(16.dp), focusedScale = 1f,
        background = Color(0x12FFFFFF), focusedBackground = Color(0x1FFFFFFF),
        modifier = modifier.fillMaxWidth().height(236.dp),
    ) {
        Row(Modifier.fillMaxSize().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.foundation.Image(
                img, "QR code", Modifier.size(200.dp).background(Color.White, RoundedCornerShape(12.dp)).padding(6.dp),
                filterQuality = androidx.compose.ui.graphics.FilterQuality.None,
            )
            Spacer(Modifier.width(24.dp))
            Column {
                Text("Aponte a câmera do celular", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = Palette.TextPrimary)
                Text(item.caption, fontSize = 14.sp, color = Palette.TextSecondary, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
private fun ItemRow(item: Item, modifier: Modifier) {
    when (item) {
        is Header -> Text(
            item.text.uppercase(), fontSize = 12.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.SemiBold,
            color = Palette.TextTertiary, modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 2.dp),
        )
        is Choice -> RowTile(item.label, item.value, item.hint, arrows = true, modifier = modifier.onPreviewKeyEvent { ev ->
            when (ev.key) {
                Key.DirectionLeft -> { if (ev.type == KeyEventType.KeyDown) item.step(-1); true }
                Key.DirectionRight -> { if (ev.type == KeyEventType.KeyDown) item.step(+1); true }
                else -> false
            }
        }) { item.step(+1) }
        is Toggle -> RowTile(item.label, if (item.on) "Ligado" else "Desligado", item.hint, toggle = item.on,
            modifier = modifier.onPreviewKeyEvent { ev ->
                when (ev.key) {
                    Key.DirectionLeft -> { if (ev.type == KeyEventType.KeyDown && item.on) item.set(false); true }
                    Key.DirectionRight -> { if (ev.type == KeyEventType.KeyDown && !item.on) item.set(true); true }
                    else -> false
                }
            }) { item.set(!item.on) }
        is Action -> RowTile(item.label, item.value, item.hint, chevron = true, modifier = modifier) { item.run() }
        is Info -> RowTile(item.label, item.value, null, modifier = modifier) { }
        is KeyRow -> RowTile(item.label, item.value, item.hint, chevron = true, modifier = modifier.onPreviewKeyEvent { ev ->
            if (ev.key == Key.DirectionLeft) { if (ev.type == KeyEventType.KeyDown) item.clear(); true } else false
        }) { item.capture() }
        is Qr -> QrRow(item, modifier)
    }
}

@Composable
private fun RowTile(
    label: String, value: String, hint: String?, modifier: Modifier,
    arrows: Boolean = false, chevron: Boolean = false, toggle: Boolean? = null, onClick: () -> Unit,
) {
    FocusTile(
        onClick = onClick, shape = RoundedCornerShape(16.dp), focusedScale = 1.01f,
        background = Color(0x12FFFFFF), focusedBackground = Color(0x2EFFFFFF),
        modifier = modifier.fillMaxWidth().height(if (hint != null) 66.dp else 54.dp),
    ) { focused ->
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Palette.TextPrimary, maxLines = 1)
                if (hint != null) Text(hint, fontSize = 12.sp, color = Palette.TextSecondary, maxLines = 1)
            }
            if (arrows) Text("‹  ", fontSize = 18.sp, color = if (focused) Palette.TextPrimary else Color.Transparent)
            if (toggle != null) {
                Box(
                    Modifier.width(44.dp).height(26.dp).background(if (toggle) Palette.Cool else Color(0x33FFFFFF), RoundedCornerShape(50)),
                    contentAlignment = if (toggle) Alignment.CenterEnd else Alignment.CenterStart,
                ) { Box(Modifier.padding(2.dp).size(22.dp).background(Color.White, RoundedCornerShape(50))) }
            } else {
                Text(value, fontSize = 15.sp, color = if (focused) Palette.TextPrimary else Palette.TextSecondary, maxLines = 1)
            }
            if (arrows) Text("  ›", fontSize = 18.sp, color = if (focused) Palette.TextPrimary else Color.Transparent)
            if (chevron) Text("  ›", fontSize = 18.sp, color = Palette.TextSecondary)
        }
    }
}

// ---------- Seções ----------

private fun remoteItems(c: Config, capture: (KeyAction) -> Unit): List<Item> = buildList {
    add(Header("Atalhos (funcionam em qualquer app)"))
    KeyAction.entries.forEach { a ->
        val code = c.keyFor(a)
        add(KeyRow(
            a.label, keyName(code),
            if (code == 0) "OK e depois o botão do controle que você quer usar" else "OK troca o botão  ·  ◀ remove",
            capture = { capture(a) }, clear = { Settings.update { it.withKey(a, 0) } },
        ))
    }
    add(Toggle("Mostrar aviso ao usar um atalho", c.keyToast, "Ex.: \"TV desliga em 30 min\" no canto da tela") { v -> Settings.update { it.copy(keyToast = v) } })
    add(Header("Sem botão sobrando no controle?"))
    add(Info("O painel também abre pelo ⏱ da tela inicial", "e pelo celular"))
}

private fun tvItems(ctx: Context, c: Config, apps: List<AppEntry>): List<Item> {
    val appOpts = listOf<String?>(null) + apps.map { it.packageName }
    fun appName(p: String?) = p?.let { pkg -> apps.firstOrNull { it.packageName == pkg }?.label ?: pkg } ?: "Tela inicial"
    return buildList {
        add(Header("Timer de desligar (no painel)"))
        add(Choice("Avisar antes de desligar", if (c.warnBeforeMin == 0) "Não avisar" else "${c.warnBeforeMin} min antes") { d ->
            Settings.update { it.copy(warnBeforeMin = listOf(0, 1, 2, 5).step(it.warnBeforeMin, d)) }
        })
        add(Choice("Ao apertar o botão do painel no aviso", "Adiar ${c.snoozeMin} min") { d ->
            Settings.update { it.copy(snoozeMin = listOf(10, 15, 30, 60).step(it.snoozeMin, d)) }
        })
        add(Header("Despertador"))
        add(Toggle("Despertador", c.alarm.enabled, "Liga a TV sozinha no horário") { v -> Settings.update { it.copy(alarm = it.alarm.copy(enabled = v)) } })
        if (c.alarm.enabled) {
            add(Choice("Horário", formatMinute(c.alarm.minute)) { d -> Settings.update { it.copy(alarm = it.alarm.copy(minute = timeStep(it.alarm.minute, d))) } })
            add(Choice("Dias", c.alarm.days.label) { d -> Settings.update { it.copy(alarm = it.alarm.copy(days = Days.entries.step(it.alarm.days, d))) } })
            add(Choice("Abrir", appName(c.alarmApp)) { d -> Settings.update { it.copy(alarmApp = appOpts.step(it.alarmApp, d)) } })
            add(Action("▶  Testar o despertador agora", "", "Liga a tela e abre o app escolhido") { Automation.fire(ctx, "__despertador") })
        }
    }
}

private fun homeItems(c: Config, pickCity: () -> Unit): List<Item> = buildList {
    add(Header("Na tela inicial"))
    add(Toggle("Clima ao lado do relógio", c.weatherOn) { v -> Settings.update { it.copy(weatherOn = v) } })
    add(Action("Cidade do clima", c.cityName.ifEmpty { "Escolher" }, null, pickCity))
    add(Header("Modo noite"))
    add(Toggle("Modo noite", c.nightOn, "Tela inicial mais escura e com luz mais quente") { v -> Settings.update { it.copy(nightOn = v) } })
    if (c.nightOn) {
        add(Choice("Começa às", formatMinute(c.nightFrom)) { d -> Settings.update { it.copy(nightFrom = timeStep(it.nightFrom, d)) } })
        add(Choice("Termina às", formatMinute(c.nightTo)) { d -> Settings.update { it.copy(nightTo = timeStep(it.nightTo, d)) } })
        add(Choice("Intensidade", listOf("Leve", "Média", "Forte")[c.nightLevel.coerceIn(0, 2)]) { d ->
            Settings.update { it.copy(nightLevel = listOf(0, 1, 2).step(it.nightLevel, d)) }
        })
    }
}

private fun saverItems(ctx: Context, c: Config): List<Item> = listOf(
    Header("O que aparece"),
    Info("Relógio e data", "Sempre"),
    Toggle("Clima", c.saverWeather) { v -> Settings.update { it.copy(saverWeather = v) } },
    Header("Ativar"),
    Action("Escolher o protetor de tela do Android", "", "Selecione \"MinhaTV\" e o tempo para ligar") {
        val intents = listOf(
            android.content.Intent(android.provider.Settings.ACTION_DREAM_SETTINGS),
            android.content.Intent().setClassName("com.android.tv.settings", "com.android.tv.settings.device.display.daydream.DaydreamActivity"),
            android.content.Intent(android.provider.Settings.ACTION_SETTINGS),
        ).map { it.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK) }
        for (i in intents) if (runCatching { ctx.startActivity(i) }.isSuccess) break
    },
)

private fun phoneItems(ctx: Context, c: Config, remote: TvRemote.State): List<Item> = buildList {
    add(Toggle("Controle pelo celular", c.phoneOn, "Abra o endereço abaixo no navegador do celular (mesmo Wi-Fi)") { v -> Settings.update { it.copy(phoneOn = v) } })
    if (c.phoneOn) {
        val addr = PhoneServer.address()
        if (addr != null) add(Qr(
            if (c.phonePinOn) "$addr/#pin=${c.phonePin}" else addr,
            if (c.phonePinOn) "Mesmo Wi-Fi da TV. O PIN já vai junto — não precisa digitar." else "Mesmo Wi-Fi da TV.",
        ))
        add(Info("Endereço", addr ?: "sem rede"))
        add(Header("Controle remoto pelo celular"))
        add(Info("Modo", when {
            remote.problem == TvRemote.Problem.ADB_OFF -> "Limitado · Depuração desligada"
            remote.problem == TvRemote.Problem.DENIED -> "Limitado · Depuração não autorizada"
            remote.problem == TvRemote.Problem.ERROR -> "Limitado · não consegui conectar"
            else -> remote.mode.label
        }))
        if (remote.mode != TvRemote.Mode.FULL) {
            // Passo a passo para liberar setas e OK pelo celular (uma vez só).
            fun open(vararg actions: String) {
                for (a in actions) if (runCatching { ctx.startActivity(android.content.Intent(a).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) break
            }
            add(Header("Liberar setas e OK pelo celular (uma vez só)"))
            add(Action("1. Abrir \"Sobre\"", "", "Desça até \"Build\" (ou \"Versão\") e aperte OK 7 vezes") {
                open(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS, android.provider.Settings.ACTION_SETTINGS)
            })
            add(Action("2. Abrir \"Opções do desenvolvedor\"", "", "Ligue \"Depuração USB\" e, se existir, \"Depuração por rede\"") {
                open(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, android.provider.Settings.ACTION_SETTINGS)
            })
            add(Action("3. Testar", "", "A TV pergunta \"Permitir depuração?\": marque \"Sempre permitir\" e OK") { TvRemote.connectNow() })
            add(Info("Sem isso, o celular controla", "voltar, início, volume e mídia"))
        }
        add(Header("Opções"))
        add(Toggle("Ligar a TV pelo celular", c.phoneWake, "Mantém a TV na rede com a tela desligada (gasta um pouco mais de energia)") { v ->
            Settings.update { it.copy(phoneWake = v) }
        })
        add(Choice("Porta", c.phonePort.toString()) { d -> Settings.update { it.copy(phonePort = listOf(8080, 8081, 8888, 9000).step(it.phonePort, d)) } })
        add(Toggle("Pedir PIN", c.phonePinOn, "Recomendado: só quem souber o PIN controla a TV") { v -> Settings.update { it.copy(phonePinOn = v) } })
        if (c.phonePinOn) {
            add(Info("PIN", c.phonePin))
            add(Action("Gerar um PIN novo", "", "Os celulares terão que digitar de novo") { Settings.update { it.copy(phonePin = Settings.newPin()) } })
        }
    }
}

private fun systemItems(android: () -> Unit, network: () -> Unit): List<Item> = listOf(
    Action("Configurações do Android", "", null, android),
    Action("Rede e internet", "", null, network),
    Info("Versão do MinhaTV", com.minhatv.launcher.BuildConfig.VERSION_NAME),
)

// ---------- Escolher cidade ----------

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
private fun CityDialog(onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val field = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { field.requestFocus() } }
    fun search() = scope.launch {
        error = null
        runCatching { Weather.search(text) }
            .onSuccess { results = it; if (it.isEmpty()) error = "Nenhuma cidade encontrada" }
            .onFailure { error = "Sem internet ou serviço fora do ar" }
    }
    Box(Modifier.fillMaxSize().background(Color(0xE6000000)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(560.dp).background(Color(0xFF1C1C21), RoundedCornerShape(24.dp)).padding(28.dp)
                .focusGroup().focusProperties { exit = { FocusRequester.Cancel } },
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Cidade do clima", fontSize = 22.sp, fontWeight = FontWeight.Medium, color = Palette.TextPrimary)
            Text("Digite o nome e aperte OK no teclado", fontSize = 13.sp, color = Palette.TextSecondary)
            BasicTextField(
                value = text, onValueChange = { text = it }, singleLine = true,
                textStyle = TextStyle(color = Palette.TextPrimary, fontSize = 20.sp),
                cursorBrush = SolidColor(Palette.TextPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }, onDone = { search() }),
                modifier = Modifier.fillMaxWidth().background(Color(0x1FFFFFFF), RoundedCornerShape(12.dp))
                    .padding(14.dp).focusRequester(field),
            )
            RowTile("Buscar", "", null, Modifier, chevron = true) { search() }
            error?.let { Text(it, fontSize = 13.sp, color = Color(0xFFFF6B6B)) }
            results?.forEach { p ->
                RowTile(p.name, "", null, Modifier) {
                    Settings.update { it.copy(cityName = p.name, cityLat = p.lat, cityLon = p.lon) }
                    Weather.refreshIfStale(force = true)
                    onClose()
                }
            }
        }
    }
}
