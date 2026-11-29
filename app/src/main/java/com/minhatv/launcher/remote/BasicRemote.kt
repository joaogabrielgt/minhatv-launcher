package com.minhatv.launcher.remote

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.minhatv.launcher.panel.RemoteKeyService
import com.minhatv.launcher.remote.TvRemote.Key
import java.util.concurrent.Executors

/**
 * Controle "básico" pelo celular, para quando a TV não tem o serviço de controle remoto nem ADB.
 * Só o que qualquer app consegue fazer:
 * - Voltar e Início: ações globais do serviço de acessibilidade;
 * - volume e mídia: AudioManager (vale para o app que estiver tocando);
 * - texto: preenche o campo de texto focado (quando o app usa um campo de texto comum do Android).
 * Setas e OK não dá: o Android não deixa um app comum apertar teclas em outros apps.
 */
object BasicRemote {
    private const val TAG = "BasicRemote"
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "basic-remote").apply { isDaemon = true } }
    private lateinit var app: Context

    fun init(c: Context) { app = c.applicationContext }

    private val MEDIA = setOf(Key.PLAY_PAUSE, Key.NEXT, Key.PREV, Key.REWIND, Key.FORWARD, Key.VOL_UP, Key.VOL_DOWN, Key.MUTE)

    /** Teclas que este modo consegue fazer agora (o celular apaga as outras). */
    fun supported(): Set<Key> = if (RemoteKeyService.instance != null) MEDIA + setOf(Key.BACK, Key.HOME) else MEDIA

    fun press(key: Key, long: Boolean) = worker.execute {
        runCatching { doPress(key) }.onFailure { Log.w(TAG, "tecla $key: ${it.message}") }
    }

    private fun doPress(key: Key) {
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
