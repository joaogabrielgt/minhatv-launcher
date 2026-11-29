package com.minhatv.launcher.panel

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.minhatv.launcher.MainActivity
import com.minhatv.launcher.Prefs
import com.minhatv.launcher.automation.Automation
import com.minhatv.launcher.remote.PhoneServer
import com.minhatv.launcher.settings.KeyAction
import com.minhatv.launcher.settings.Settings
import com.minhatv.launcher.ui.Goodbye
import com.minhatv.launcher.ui.TopChip
import com.minhatv.launcher.weather.Weather
import com.minhatv.launcher.ui.Motion
import com.minhatv.launcher.ui.WakeSplash
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import kotlinx.coroutines.CoroutineScope
import androidx.compose.ui.platform.AndroidUiDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Serviço de acessibilidade: escuta os botões do controle em qualquer app e desenha o painel por cima,
 * sem pausar o vídeo. Enquanto o painel está aberto, as teclas do direcional vão para o painel.
 * Também desenha a saudação ao ligar, a despedida ao desligar e os avisos no canto.
 */
class RemoteKeyService : AccessibilityService(), LifecycleOwner, SavedStateRegistryOwner {

    companion object {
        private const val TAG = "RemoteKeyService"
        @Volatile var instance: RemoteKeyService? = null
            private set
        /** Quando não-nulo, a próxima tecla apertada é entregue aqui (tela "aperte o botão"). */
        @Volatile var captureNextKey: ((Int) -> Unit)? = null

        val RESERVED_KEYS = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE,
        )
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    private var overlay: ComposeView? = null
    private val visible = mutableStateOf(false)
    private val controller by lazy {
        TvPanelController(onClose = { hidePanel() }, onPowerOff = { sleepWithAnimation() })
    }

    // Animações de tela cheia desenhadas na mesma janela do painel (por cima de qualquer app).
    private val splash = Animatable(1f)
    private val goodbye = Animatable(0f)
    // AndroidUiDispatcher traz o relógio de quadros que o Animatable precisa (Dispatchers.Main não tem).
    private val animScope = CoroutineScope(SupervisorJob() + AndroidUiDispatcher.Main)
    private var goodbyeJob: Job? = null

    /** Aviso rápido no canto (ex.: "TV desliga em 30 min") e aviso fixo antes de a TV desligar. */
    private val toast = mutableStateOf<String?>(null)
    private val warning = mutableStateOf<String?>(null)
    private var toastJob: Job? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    hidePanel()
                    holdNetwork(true)
                    TvTimer.set(0)  // desligou por outro caminho: o timer da TV perde o sentido
                    goodbyeJob?.cancel()
                    animScope.launch { goodbye.snapTo(0f) }
                }
                Intent.ACTION_SCREEN_ON -> {
                    holdNetwork(false)
                    // Se o launcher estava na frente, ele mesmo faz a saudação (com a entrada em cascata).
                    if (MainActivity.sleptOnTop) MainActivity.sleptOnTop = false else playWakeSplash()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedState.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override fun onServiceConnected() {
        instance = this
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF)
        })
        Settings.init(this)
        com.minhatv.launcher.remote.TvRemote.init(this)
        Weather.start()
        PhoneServer.apply(this)
        Automation.reschedule(this)
        Settings.onChange {
            main.post {
                holdNetwork(!getSystemService(android.os.PowerManager::class.java).isInteractive)
                PhoneServer.apply(this)
                Automation.reschedule(this)
                Weather.refreshIfStale()
            }
        }
        animScope.launch { watchTvTimer() }
    }

    private val main = android.os.Handler(android.os.Looper.getMainLooper())

    private var cpuLock: android.os.PowerManager.WakeLock? = null
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null

    /**
     * Com a tela desligada a box entra em suspensão e some da rede — o celular não consegue mandar "ligar".
     * Se a opção estiver ligada, segura a CPU e o Wi-Fi acordados enquanto a tela estiver apagada.
     */
    @Suppress("DEPRECATION")
    private fun holdNetwork(screenOff: Boolean) {
        val want = screenOff && Settings.value.phoneOn && Settings.value.phoneWake
        if (want && cpuLock == null) {
            cpuLock = getSystemService(android.os.PowerManager::class.java)
                .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "MinhaTV:rede").apply { acquire() }
            wifiLock = applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
                .createWifiLock(android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF, "MinhaTV:wifi").apply { acquire() }
            Log.i(TAG, "tela apagada: mantendo a rede ligada para o celular")
        } else if (!want && cpuLock != null) {
            runCatching { cpuLock?.release() }; runCatching { wifiLock?.release() }
            cpuLock = null; wifiLock = null
        }
    }

    /** Mostra o aviso "a TV desliga em…" quando falta pouco para o timer da TV. */
    private suspend fun watchTvTimer() {
        while (true) {
            val at = TvTimer.offAt.value
            val cfg = Settings.value
            val left = at?.let { it - System.currentTimeMillis() }
            warning.value = if (left != null && cfg.warnBeforeMin > 0 && left <= cfg.warnBeforeMin * 60_000L && left > 0) {
                val secs = (left / 1000).toInt()
                val key = if (Prefs.panelKey(this) == KeyEvent.KEYCODE_PROG_BLUE) "🔵" else "botão do painel"
                "A TV desliga em %d:%02d  ·  %s adia %d min".format(secs / 60, secs % 60, key, cfg.snoozeMin)
            } else null
            if (warning.value != null) ensureOverlay()
            delay(1_000)
        }
    }

    private fun snoozeTv() {
        if (TvTimer.offAt.value == null) return
        val total = TvTimer.minutesLeft() + Settings.value.snoozeMin
        TvTimer.set(total)
        warning.value = null
        showToast("⏱  TV desliga em $total min")
    }

    fun showToast(text: String) {
        if (!Settings.value.keyToast) return
        ensureOverlay()
        toast.value = text
        toastJob?.cancel()
        toastJob = animScope.launch { delay(2_500); toast.value = null }
    }

    /** Executa o atalho de um botão colorido. */
    private fun runAction(action: KeyAction) {
        when (action) {
            KeyAction.NONE -> Unit
            KeyAction.PANEL -> togglePanel()
            KeyAction.TV_TIMER -> {
                val total = TvTimer.minutesLeft() + 15
                TvTimer.set(total)
                showToast("⏱  TV desliga em $total min")
            }
            KeyAction.TV_OFF -> sleepWithAnimation()
        }
    }

    private fun playWakeSplash() {
        ensureOverlay()
        animScope.launch {
            splash.snapTo(0f)
            delay(Motion.WAKE_HOLD_MS.toLong())
            splash.animateTo(1f, tween(Motion.SPLASH_MS, easing = LinearEasing))
        }
    }

    /** "Até logo" + efeito de TV de tubo desligando, e então põe a TV box para dormir. */
    fun sleepWithAnimation() {
        if (goodbyeJob?.isActive == true) return
        hidePanel()
        ensureOverlay()
        goodbyeJob = animScope.launch {
            goodbye.snapTo(0f)
            goodbye.animateTo(1f, tween(Motion.GOODBYE_MS, easing = LinearEasing))
            val ok = performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            Log.i(TAG, "dormir: $ok")
            delay(if (ok) 4_000 else 300)  // se não dormiu, não deixa a tela preta presa
            goodbye.snapTo(0f)
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_POWER) Log.i(TAG, "power: action=${event.action} repeat=${event.repeatCount}")

        captureNextKey?.let { cb ->
            // Teclas de navegação nunca viram o botão do painel (senão o OK/direcional "quebrariam").
            if (code in RESERVED_KEYS) return false
            if (event.action == KeyEvent.ACTION_UP) { captureNextKey = null; cb(code) }
            return true
        }

        if (code == Prefs.panelKey(this)) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                if (warning.value != null) snoozeTv() else togglePanel()
            }
            return true
        }

        val action = Settings.value.keyAction(code)
        if (action != KeyAction.NONE) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) runAction(action)
            return true
        }

        if (visible.value) {
            // Consome tudo enquanto o painel está aberto (senão o app de trás também reage).
            if (!controller.onKey(event) && code == KeyEvent.KEYCODE_HOME) {
                if (event.action == KeyEvent.ACTION_DOWN) hidePanel()
                return false
            }
            return code != KeyEvent.KEYCODE_HOME && code != KeyEvent.KEYCODE_VOLUME_UP &&
                code != KeyEvent.KEYCODE_VOLUME_DOWN && code != KeyEvent.KEYCODE_VOLUME_MUTE
        }
        return false
    }

    fun togglePanel() = if (visible.value) hidePanel() else showPanel()

    fun showPanel() {
        ensureOverlay()
        controller.onOpen()
        visible.value = true
    }

    fun hidePanel() {
        visible.value = false
    }

    private fun ensureOverlay() {
        if (overlay != null) return
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@RemoteKeyService)
            setViewTreeSavedStateRegistryOwner(this@RemoteKeyService)
            setContent {
                val offAt by TvTimer.offAt.collectAsState()
                AnimatedVisibility(
                    visible = visible.value,
                    enter = slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(200)),
                    exit = slideOutHorizontally(tween(200)) { it / 3 } + fadeOut(tween(160)),
                ) {
                    TvPanel(offAt, controller)
                }
                TopChip(warning.value ?: toast.value, important = warning.value != null)
                WakeSplash(splash.value)
                Goodbye(goodbye.value)
            }
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.END }
        getSystemService(WindowManager::class.java).addView(view, lp)
        overlay = view
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit

    override fun onDestroy() {
        instance = null
        runCatching { unregisterReceiver(screenReceiver) }
        PhoneServer.stop()
        holdNetwork(false)
        animScope.cancel()
        overlay?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
        overlay = null
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }
}
