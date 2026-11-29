package com.minhatv.launcher

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.minhatv.launcher.panel.RemoteKeyService
import com.minhatv.launcher.panel.TvPanel
import com.minhatv.launcher.panel.TvPanelController
import com.minhatv.launcher.panel.TvTimer
import com.minhatv.launcher.settings.Settings
import com.minhatv.launcher.settings.SettingsScreen
import com.minhatv.launcher.ui.HomeScreen
import com.minhatv.launcher.weather.Weather
import com.minhatv.launcher.ui.MinhaTVTheme
import com.minhatv.launcher.ui.NetworkKind
import com.minhatv.launcher.ui.Palette

class MainActivity : ComponentActivity() {

    companion object {
        /** A TV dormiu com o launcher na frente: ele mesmo toca a saudação ao acordar (o serviço não precisa). */
        @Volatile var sleptOnTop = false
    }

    private enum class Screen { HOME, CAPTURE_KEY, SETTINGS }

    private var apps by mutableStateOf<List<AppEntry>>(emptyList())
    private var favorites by mutableStateOf<List<AppEntry>>(emptyList())
    private var screen by mutableStateOf(Screen.HOME)
    private var menuFor by mutableStateOf<AppEntry?>(null)
    private var movingApp by mutableStateOf<AppEntry?>(null)
    private var panelKey by mutableIntStateOf(KeyEvent.KEYCODE_PROG_BLUE)
    private var network by mutableStateOf(NetworkKind.NONE)
    private var introKey by mutableIntStateOf(1)   // 1 = toca a saudação ao abrir pela primeira vez
    private var returnKey by mutableIntStateOf(0)
    private var homeKey by mutableIntStateOf(0)
    private var captureReturn = Screen.HOME
    private var stoppedBySleep = false
    private var stoppedByApp = false

    // Painel dentro do launcher — usado só se o serviço de acessibilidade não estiver ativo.
    private var localPanel by mutableStateOf(false)
    private val localController by lazy { TvPanelController(onClose = { localPanel = false }) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Settings.init(this)
        Weather.start()
        // O celular funciona mesmo sem o serviço de acessibilidade (só volume, mídia e abrir apps).
        com.minhatv.launcher.remote.PhoneServer.init(this)
        setContent {
            MinhaTVTheme {
                val tvOffAt by TvTimer.offAt.collectAsState()
                val cfg by Settings.flow.collectAsState()
                BackHandler(enabled = screen == Screen.CAPTURE_KEY) {
                    RemoteKeyService.captureNextKey = null; pendingCapture = null; screen = captureReturn
                }
                Box(Modifier.fillMaxSize()) {
                    when (screen) {
                        Screen.HOME -> HomeScreen(
                            favorites = favorites,
                            others = apps.filter { a -> favorites.none { it.packageName == a.packageName } },
                            onOpen = { launchApp(it) },
                            tvOffAt = tvOffAt,
                            onPanel = { openPanel() },
                            onPanelKey = { startKeyCapture() },
                            network = network,
                            onNetwork = { openNetworkSettings() },
                            onSettings = { screen = Screen.SETTINGS },
                            onAppMenu = { menuFor = it },
                            movingPackage = movingApp?.packageName,
                            onPower = { RemoteKeyService.instance?.sleepWithAnimation() },
                            introKey = introKey,
                            returnKey = returnKey,
                            homeKey = homeKey,
                            menuFor = menuFor,
                            menuActions = menuFor?.let { app ->
                                com.minhatv.launcher.ui.AppMenuActions(
                                    isFavorite = favorites.any { it.packageName == app.packageName },
                                    onMove = { movingApp = app; menuFor = null },
                                    onToggleFavorite = { toggleFavorite(app); menuFor = null },
                                    onInfo = { menuFor = null; openAppInfo(app) },
                                    onUninstall = { menuFor = null; uninstall(app) },
                                    onDismiss = { menuFor = null },
                                )
                            },
                        )
                        Screen.CAPTURE_KEY -> CaptureKeyScreen()
                        Screen.SETTINGS -> SettingsScreen(
                            apps = apps,
                            panelKeyName = keyName(panelKey),
                            onCapturePanelKey = { startKeyCapture() },
                            onAndroidSettings = { openSystemSettings() },
                            onNetwork = { openNetworkSettings() },
                            onBack = { screen = Screen.HOME },
                        )
                    }
                    if (menuFor != null) BackHandler { menuFor = null }
                    if (localPanel) TvPanel(tvOffAt, localController)
                }
            }
        }
    }

    /** Botão Home (o launcher é singleTask, então chega aqui): fecha menus e volta a seleção ao primeiro app. */
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.action == android.content.Intent.ACTION_MAIN && intent.hasCategory(android.content.Intent.CATEGORY_HOME)) {
            menuFor = null; movingApp = null
            if (screen != Screen.HOME) { RemoteKeyService.captureNextKey = null; pendingCapture = null; screen = Screen.HOME }
            if (RemoteKeyService.instance == null) localPanel = false
            homeKey++
        }
    }

    override fun onStart() {
        super.onStart()
        when {
            stoppedBySleep -> introKey++
            stoppedByApp -> returnKey++
        }
        stoppedBySleep = false; stoppedByApp = false
    }

    override fun onStop() {
        super.onStop()
        val awake = getSystemService(android.os.PowerManager::class.java).isInteractive
        if (awake) stoppedByApp = true else { stoppedBySleep = true; sleptOnTop = true }
    }

    private fun launchApp(app: AppEntry) {
        val opts = android.app.ActivityOptions.makeCustomAnimation(this, R.anim.app_enter, R.anim.hold)
        runCatching { startActivity(app.launchIntent, opts.toBundle()) }
            .onFailure { runCatching { startActivity(app.launchIntent) } }
    }

    override fun onResume() {
        super.onResume()
        panelKey = Prefs.panelKey(this)
        apps = Apps.loadAll(this)
        favorites = Apps.favorites(this, apps)
        network = currentNetwork()
    }

    override fun onPause() {
        super.onPause()
        if (RemoteKeyService.instance == null) localPanel = false
    }

    private fun openPanel() {
        val svc = RemoteKeyService.instance
        if (svc != null) svc.showPanel() else { localController.onOpen(); localPanel = true }
    }

    /** Abre as Configurações do Android TV (com alternativa para o app genérico). */
    private fun openSystemSettings() {
        val intents = listOf(
            android.content.Intent(android.provider.Settings.ACTION_SETTINGS),
            android.content.Intent().setClassName("com.android.tv.settings", "com.android.tv.settings.MainSettings"),
        )
        for (i in intents) {
            if (runCatching { startActivity(i) }.isSuccess) return
        }
    }

    private fun currentNetwork(): NetworkKind = runCatching {
        val cm = getSystemService(android.net.ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return NetworkKind.NONE
        when {
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkKind.ETHERNET
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> NetworkKind.WIFI
            else -> NetworkKind.NONE
        }
    }.getOrDefault(NetworkKind.NONE)

    private fun openNetworkSettings() {
        for (action in listOf(android.provider.Settings.ACTION_WIFI_SETTINGS, android.provider.Settings.ACTION_WIRELESS_SETTINGS)) {
            if (runCatching { startActivity(android.content.Intent(action)) }.isSuccess) return
        }
        openSystemSettings()
    }

    private fun keyName(code: Int): String = when (code) {
        KeyEvent.KEYCODE_PROG_BLUE -> "Azul"
        KeyEvent.KEYCODE_PROG_RED -> "Vermelho"
        KeyEvent.KEYCODE_PROG_GREEN -> "Verde"
        KeyEvent.KEYCODE_PROG_YELLOW -> "Amarelo"
        else -> KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
    }

    private fun startKeyCapture() {
        captureReturn = if (screen == Screen.SETTINGS) Screen.SETTINGS else Screen.HOME
        screen = Screen.CAPTURE_KEY
        val done: (Int) -> Unit = { code ->
            runOnUiThread {
                if (code != KeyEvent.KEYCODE_BACK && code != KeyEvent.KEYCODE_HOME) {
                    Prefs.setPanelKey(this, code); panelKey = code
                }
                screen = captureReturn
            }
        }
        if (RemoteKeyService.instance != null) RemoteKeyService.captureNextKey = done else pendingCapture = done
    }

    private var pendingCapture: ((Int) -> Unit)? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Modo mover: ◀ ▶ trocam o app de lugar; OK/Voltar terminam. Consome tudo.
        movingApp?.let { app ->
            if (event.action == KeyEvent.ACTION_DOWN) when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> moveFavorite(app, -1)
                KeyEvent.KEYCODE_DPAD_RIGHT -> moveFavorite(app, +1)
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
                KeyEvent.KEYCODE_BACK -> movingApp = null
            }
            return true
        }
        pendingCapture?.let { cb ->
            if (event.keyCode in RemoteKeyService.RESERVED_KEYS) return true // ignora; espera outro botão
            if (event.action == KeyEvent.ACTION_UP) { pendingCapture = null; cb(event.keyCode) }
            return true
        }
        // Na tela de captura com serviço ativo: o OK/direcional não fazem nada aqui.
        if (screen == Screen.CAPTURE_KEY && event.keyCode in RemoteKeyService.RESERVED_KEYS) return true
        // Sem serviço: o próprio launcher abre o painel com o botão configurado.
        if (RemoteKeyService.instance == null) {
            if (event.keyCode == panelKey) {
                if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    if (localPanel) localPanel = false else openPanel()
                }
                return true
            }
            if (localPanel) {
                localController.onKey(event)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun openAppInfo(app: AppEntry) = runCatching {
        startActivity(
            android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:${app.packageName}"))
        )
    }

    /** Abre a confirmação de desinstalação do próprio Android. */
    private fun uninstall(app: AppEntry) = runCatching {
        startActivity(
            android.content.Intent(android.content.Intent.ACTION_DELETE, android.net.Uri.parse("package:${app.packageName}"))
        )
    }

    /** Move um favorito uma posição para a esquerda (-1) ou direita (+1). */
    private fun moveFavorite(app: AppEntry, dir: Int) {
        val list = favorites.map { it.packageName }.toMutableList()
        val i = list.indexOf(app.packageName)
        val j = i + dir
        if (i < 0 || j !in list.indices) return
        list[i] = list[j].also { list[j] = list[i] }
        Prefs.setFavorites(this, list)
        favorites = Apps.favorites(this, apps)
    }

    private fun toggleFavorite(app: AppEntry) {
        val current = favorites.map { it.packageName }.toMutableList()
        if (!current.remove(app.packageName)) current += app.packageName
        Prefs.setFavorites(this, current)
        favorites = Apps.favorites(this, apps)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Launcher: Voltar na tela inicial não sai para lugar nenhum.
        if (onBackPressedDispatcher.hasEnabledCallbacks()) onBackPressedDispatcher.onBackPressed()
    }

}

@androidx.compose.runtime.Composable
private fun CaptureKeyScreen() {
    Box(Modifier.fillMaxSize().background(Color(0xCC000000)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Aperte o botão que vai abrir o painel", fontSize = 32.sp, fontWeight = FontWeight.SemiBold, color = Palette.TextPrimary)
            Text("Use um botão colorido ou numérico  •  Voltar cancela", fontSize = 18.sp, color = Palette.TextSecondary)
        }
    }
}

private val Int.dp get() = androidx.compose.ui.unit.Dp(this.toFloat())
