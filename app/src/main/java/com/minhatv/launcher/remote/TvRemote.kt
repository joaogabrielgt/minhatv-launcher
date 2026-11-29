package com.minhatv.launcher.remote

import android.content.Context
import android.util.Log
import android.view.KeyEvent
import dadb.AdbKeyPair
import dadb.AdbShellStream
import dadb.Dadb
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors

/**
 * Controle da TV pelo celular, em dois modos:
 *
 * 1. **Completo (ADB)** — apps comuns não podem apertar teclas em outros apps. Com a Depuração ligada nas Opções
 *    do desenvolvedor, o app se conecta ao ADB da própria TV (127.0.0.1:5555) e cria um controle virtual com o
 *    comando `hid` (uhid): cada tecla chega na hora, como num controle Bluetooth. Na 1ª vez a TV pergunta
 *    "Permitir depuração?" ("Sempre permitir").
 * 2. **Limitado** ([BasicRemote]) — sem a Depuração: voltar, início, volume e mídia.
 *
 * Obs.: o "serviço de controle remoto do Android TV" (o do app Google TV, portas 6466/6467) não serve aqui:
 * ele pareia, mas recusa comandos vindos da própria TV (testado em 2026-11-29) — só aceita outro aparelho.
 */
object TvRemote {
    private const val TAG = "TvRemote"
    private const val ADB_PORT = 5555
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "tv-remote").apply { isDaemon = true } }
    private lateinit var app: Context
    @Volatile private var adb: Dadb? = null
    @Volatile private var hid: AdbShellStream? = null
    @Volatile private var lastTry = 0L

    enum class Mode(val id: String, val label: String) {
        FULL("completo", "Completo"),
        CONNECTING("conectando", "Conectando…"),
        BASIC("basico", "Limitado (voltar, início, volume e mídia)"),
    }

    /** Por que não está no modo completo (mostrado no celular e nos Ajustes). */
    enum class Problem(val id: String) { NONE(""), ADB_OFF("adb_desligado"), DENIED("sem_permissao"), ERROR("erro") }

    data class State(val mode: Mode = Mode.BASIC, val problem: Problem = Problem.NONE)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    /**
     * Teclas. [code] = KEYCODE_* do Android; [usage] = código HID da página "Consumer" (o que o controle
     * virtual envia). São dois dispositivos virtuais, porque há aparelhos cujo
     * Generic.kl não tem os botões coloridos: o 2º se apresenta como um controle comum de TV box
     * (vendor 0x005d / product 0x0001), cujo .kl costuma ter as cores.
     */
    enum class Key(val code: Int, val usage: Int, val dev: Int = 1) {
        UP(KeyEvent.KEYCODE_DPAD_UP, 0x42), DOWN(KeyEvent.KEYCODE_DPAD_DOWN, 0x43),
        LEFT(KeyEvent.KEYCODE_DPAD_LEFT, 0x44), RIGHT(KeyEvent.KEYCODE_DPAD_RIGHT, 0x45),
        OK(KeyEvent.KEYCODE_DPAD_CENTER, 0x41), BACK(KeyEvent.KEYCODE_BACK, 0x224), HOME(KeyEvent.KEYCODE_HOME, 0x223),
        MENU(KeyEvent.KEYCODE_MENU, 0x40), PLAY_PAUSE(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0xCD),
        NEXT(KeyEvent.KEYCODE_MEDIA_NEXT, 0xB5), PREV(KeyEvent.KEYCODE_MEDIA_PREVIOUS, 0xB6),
        REWIND(KeyEvent.KEYCODE_MEDIA_REWIND, 0xB4), FORWARD(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, 0xB3),
        CH_UP(KeyEvent.KEYCODE_CHANNEL_UP, 0x9C), CH_DOWN(KeyEvent.KEYCODE_CHANNEL_DOWN, 0x9D),
        VOL_UP(KeyEvent.KEYCODE_VOLUME_UP, 0xE9), VOL_DOWN(KeyEvent.KEYCODE_VOLUME_DOWN, 0xEA),
        MUTE(KeyEvent.KEYCODE_VOLUME_MUTE, 0xE2),
        RED(KeyEvent.KEYCODE_PROG_RED, 0x69, 2), GREEN(KeyEvent.KEYCODE_PROG_GREEN, 0x6A, 2),
        BLUE(KeyEvent.KEYCODE_PROG_BLUE, 0x6B, 2), YELLOW(KeyEvent.KEYCODE_PROG_YELLOW, 0x6C, 2),
    }

    // Uma coleção "Consumer Control" com um único uso de 16 bits (report id 1).
    private val DESCRIPTOR = intArrayOf(
        0x05, 0x0C, 0x09, 0x01, 0xA1, 0x01, 0x85, 0x01, 0x15, 0x00, 0x26, 0xFF, 0x03,
        0x19, 0x00, 0x2A, 0xFF, 0x03, 0x75, 0x10, 0x95, 0x01, 0x81, 0x00, 0xC0,
    )

    fun init(c: Context) {
        if (::app.isInitialized) return
        app = c.applicationContext
        BasicRemote.init(c)
    }

    /** Aperta (e solta) uma tecla. [long] = segura ~0,8 s (ex.: menu do app com OK longo). */
    fun press(key: Key, long: Boolean = false) {
        when {
            hid != null -> worker.execute { pressAdb(key, long) }
            else -> {
                // Nada pronto: a tecla vai pelo modo limitado agora. Se o completo caiu por acaso (ex.: a TV dormiu),
                // tenta reconectar em segundo plano — mas não se a Depuração está desligada ou a pessoa recusou o
                // pedido (senão a pergunta "Permitir depuração?" voltaria na TV a cada minuto).
                BasicRemote.press(key, long)
                val st = _state.value
                val retry = st.mode != Mode.CONNECTING && (st.problem == Problem.NONE || st.problem == Problem.ERROR)
                if (retry && System.currentTimeMillis() - lastTry > 60_000) connectNow()
            }
        }
    }

    private fun pressAdb(key: Key, long: Boolean) {
        // Duas tentativas: se o ADB/hid caiu (ex.: a TV dormiu), reconecta e tenta de novo.
        repeat(2) { attempt ->
            val ok = runCatching {
                val h = ensureHid()
                if (long) {
                    h.write(report(key.dev, key.usage))
                    Thread.sleep(800)
                    h.write(report(key.dev, 0))
                } else {
                    h.write(report(key.dev, key.usage) + report(key.dev, 0))  // aperta e solta numa mensagem só
                }
            }.onFailure { Log.w(TAG, "tecla $key (tentativa ${attempt + 1}): ${it.message}"); dropAdb() }.isSuccess
            if (ok) return
        }
        BasicRemote.press(key, long)  // o ADB sumiu de vez: pelo menos tenta do jeito básico
    }

    /** Digita um texto no campo de texto aberto na TV (ex.: busca do YouTube). */
    fun type(text: String) {
        when {
            adb != null -> worker.execute {
                runCatching {
                    val safe = text.replace(" ", "%s").replace(Regex("[^\\p{L}\\p{N}%._@,!?:+-]"), "")
                    if (safe.isNotEmpty()) ensureAdb().shell("input text '$safe'")
                }.onFailure { Log.w(TAG, "texto: ${it.message}"); dropAdb(); BasicRemote.type(text) }
            }
            else -> BasicRemote.type(text)
        }
    }

    /** Tenta o modo completo (chamado quando o celular abre o Controle ou nos Ajustes). */
    fun connectNow() = worker.execute {
        lastTry = System.currentTimeMillis()
        // Testa a conexão com um "soltar tecla" (não faz nada na TV); se caiu, reconecta já.
        val alive = hid?.let { h -> runCatching { h.write(report(1, 0)) }.isSuccess } ?: false
        if (alive) return@execute
        dropAdb()
        if (!adbPortOpen()) {
            _state.value = State(Mode.BASIC, Problem.ADB_OFF)
            return@execute
        }
        runCatching { ensureHid() }.onFailure {
            Log.w(TAG, "ADB: ${it.message}")
            dropAdb()
            _state.value = State(Mode.BASIC, if (it is java.net.SocketTimeoutException) Problem.DENIED else Problem.ERROR)
        }
    }

    // ---------- ADB local ----------

    private fun adbPortOpen(): Boolean = runCatching {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", ADB_PORT), 800) }
    }.isSuccess

    private fun report(dev: Int, usage: Int) =
        """{"id":$dev,"command":"report","report":[1,${usage and 0xFF},${(usage shr 8) and 0xFF}]}""" + "\n"

    private fun keyPair(): AdbKeyPair {
        val dir = File(app.filesDir, "adb").apply { mkdirs() }
        val priv = File(dir, "adbkey"); val pub = File(dir, "adbkey.pub")
        if (!priv.exists() || !pub.exists()) AdbKeyPair.generate(priv, pub)
        return AdbKeyPair.read(priv, pub)
    }

    private fun ensureAdb(): Dadb {
        adb?.let { return it }
        _state.value = State(Mode.CONNECTING)
        // Tempo de leitura longo: na primeira vez a conexão espera alguém aceitar o pedido na TV.
        val d = Dadb.create("127.0.0.1", ADB_PORT, keyPair(), 5_000, 30_000)
        d.shell("echo ok")   // força a autenticação agora
        adb = d
        return d
    }

    private fun ensureHid(): AdbShellStream {
        hid?.let { return it }
        val s = ensureAdb().openShell("hid -")
        val desc = DESCRIPTOR.joinToString(",")
        s.write(
            """{"id":1,"command":"register","name":"MinhaTV Celular","vid":6353,"pid":40001,"descriptor":[$desc]}""" + "\n" +
            """{"id":2,"command":"register","name":"MinhaTV Celular Cores","vid":93,"pid":1,"descriptor":[$desc]}""" + "\n"
        )
        Thread.sleep(1_500)  // o app_process do hid leva um tempo para subir e registrar o dispositivo
        hid = s
        _state.value = State(Mode.FULL)
        Log.i(TAG, "controle virtual (ADB) pronto")
        return s
    }

    private fun dropHid() { runCatching { hid?.close() }; hid = null }
    private fun dropAdb() {
        dropHid(); runCatching { adb?.close() }; adb = null
        if (_state.value.mode == Mode.CONNECTING) _state.value = State(Mode.BASIC)
    }
}
