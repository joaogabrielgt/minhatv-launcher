package com.minhatv.launcher.remote

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import com.minhatv.launcher.panel.RemoteKeyService
import com.minhatv.launcher.remote.TvRemote.Key
import java.util.concurrent.Executors

/**
 * Controle "básico" pelo celular, para TVs sem ADB. Usa só o que qualquer app pode fazer:
 * - Voltar e Início: ações globais do serviço de acessibilidade;
 * - volume e mídia: AudioManager (vale para o app que estiver tocando);
 * - setas e OK: movem o foco pela árvore de acessibilidade. Funciona na maioria das telas de apps de TV,
 *   mas não em todas (jogos e alguns players desenham a tela sozinhos e não expõem o foco);
 * - texto: preenche o campo de texto focado.
 * Setas, OK, Voltar, Início e texto precisam do serviço "MinhaTV — botões do controle" ligado.
 */
object BasicRemote {
    private const val TAG = "BasicRemote"
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "basic-remote").apply { isDaemon = true } }
    private lateinit var app: Context

    fun init(c: Context) { app = c.applicationContext }

    /** Teclas que este modo consegue fazer (o celular esconde as outras). */
    val SUPPORTED = setOf(
        Key.UP, Key.DOWN, Key.LEFT, Key.RIGHT, Key.OK, Key.BACK, Key.HOME,
        Key.PLAY_PAUSE, Key.NEXT, Key.PREV, Key.REWIND, Key.FORWARD, Key.VOL_UP, Key.VOL_DOWN, Key.MUTE,
    )

    /** Sem o serviço de acessibilidade, só volume e mídia. */
    fun supported(): Set<Key> =
        if (RemoteKeyService.instance != null) SUPPORTED
        else setOf(Key.PLAY_PAUSE, Key.NEXT, Key.PREV, Key.REWIND, Key.FORWARD, Key.VOL_UP, Key.VOL_DOWN, Key.MUTE)

    fun press(key: Key, long: Boolean) = worker.execute {
        runCatching { doPress(key, long) }.onFailure { Log.w(TAG, "tecla $key: ${it.message}") }
    }

    private fun doPress(key: Key, long: Boolean) {
        val svc = RemoteKeyService.instance
        when (key) {
            Key.BACK -> svc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            Key.HOME -> svc?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
            Key.VOL_UP -> volume(AudioManager.ADJUST_RAISE)
            Key.VOL_DOWN -> volume(AudioManager.ADJUST_LOWER)
            Key.MUTE -> volume(AudioManager.ADJUST_TOGGLE_MUTE)
            Key.PLAY_PAUSE -> media(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
            Key.NEXT -> media(KeyEvent.KEYCODE_MEDIA_NEXT)
            Key.PREV -> media(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
            Key.REWIND -> media(KeyEvent.KEYCODE_MEDIA_REWIND)
            Key.FORWARD -> media(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
            Key.UP -> svc?.let { move(it, View.FOCUS_UP) }
            Key.DOWN -> svc?.let { move(it, View.FOCUS_DOWN) }
            Key.LEFT -> svc?.let { move(it, View.FOCUS_LEFT) }
            Key.RIGHT -> svc?.let { move(it, View.FOCUS_RIGHT) }
            Key.OK -> svc?.let { click(it, long) }
            else -> Log.i(TAG, "tecla $key não existe no modo básico")
        }
    }

    private fun volume(direction: Int) {
        app.getSystemService(AudioManager::class.java)
            .adjustSuggestedStreamVolume(direction, AudioManager.USE_DEFAULT_STREAM_TYPE, AudioManager.FLAG_SHOW_UI)
    }

    private fun media(code: Int) {
        val am = app.getSystemService(AudioManager::class.java)
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    /** Move o foco na direção pedida; se a lista ainda não mostrou o próximo item, rola e tenta de novo. */
    private fun move(svc: AccessibilityService, dir: Int) {
        val root = svc.rootInActiveWindow ?: return
        val cur = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (cur == null) { firstFocusable(root)?.performAction(AccessibilityNodeInfo.ACTION_FOCUS); return }
        var next = cur.focusSearch(dir)?.takeIf { it != cur }
        if (next == null) {
            var p = cur.parent
            while (p != null && !p.isScrollable) p = p.parent
            if (p != null && p.performAction(scrollAction(dir).id)) {
                Thread.sleep(150)
                next = svc.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.focusSearch(dir)
            }
        }
        next?.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
    }

    private fun scrollAction(dir: Int) = when (dir) {
        View.FOCUS_UP -> AccessibilityAction.ACTION_SCROLL_UP
        View.FOCUS_DOWN -> AccessibilityAction.ACTION_SCROLL_DOWN
        View.FOCUS_LEFT -> AccessibilityAction.ACTION_SCROLL_LEFT
        else -> AccessibilityAction.ACTION_SCROLL_RIGHT
    }

    /** OK = clica no item focado (ou no pai clicável mais próximo). Segurar = clique longo. */
    private fun click(svc: AccessibilityService, long: Boolean) {
        val root = svc.rootInActiveWindow ?: return
        val action = if (long) AccessibilityNodeInfo.ACTION_LONG_CLICK else AccessibilityNodeInfo.ACTION_CLICK
        var n = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        repeat(3) {
            val node = n ?: return
            if (node.performAction(action)) return
            n = node.parent
        }
    }

    /** Escreve o texto no campo focado (ou no primeiro campo de texto da tela). */
    fun type(text: String) = worker.execute {
        runCatching {
            val root = RemoteKeyService.instance?.rootInActiveWindow ?: return@runCatching
            val field = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { it.isEditable }
                ?: find(root) { it.isEditable && it.isVisibleToUser } ?: return@runCatching
            val args = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            }
            field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        }.onFailure { Log.w(TAG, "texto: ${it.message}") }
    }

    private fun firstFocusable(root: AccessibilityNodeInfo) =
        find(root) { it.isFocusable && it.isVisibleToUser && it.isEnabled }

    /** Busca em largura (limitada, para não travar em telas enormes). */
    private fun find(root: AccessibilityNodeInfo, test: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>().apply { add(root) }
        var seen = 0
        while (queue.isNotEmpty() && seen++ < 2_000) {
            val n = queue.removeFirst()
            if (test(n)) return n
            for (i in 0 until n.childCount) n.getChild(i)?.let { queue.add(it) }
        }
        return null
    }
}
