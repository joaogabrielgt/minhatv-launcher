package com.minhatv.launcher.remote

import android.content.Context
import android.util.Log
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
 * - **Completo** (ADB): apps comuns não podem simular teclas no Android. A saída é o app se conectar ao ADB da
 *   própria TV (127.0.0.1:5555, com a depuração ligada nas Opções do desenvolvedor) e rodar o comando `hid` do
 *   sistema, que cria um "controle remoto" virtual (uhid). Cada tecla vira um relatório HID e chega na hora, como
 *   num controle Bluetooth. Na primeira vez o Android pergunta na TV se permite a depuração ("Sempre permitir").
 * - **Básico** ([BasicRemote]): quando não há ADB (ou enquanto ele conecta). Usa só o que qualquer app pode fazer.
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
        FULL("completo", "Completo (ADB)"),
        CONNECTING("conectando", "Conectando… (aceite o pedido na TV)"),
        BASIC("basico", "Básico"),
    }

    /** Por que o modo completo não está disponível (mostrado no celular e nos Ajustes). */
    enum class Problem(val id: String) { NONE(""), ADB_OFF("adb_desligado"), DENIED("sem_permissao"), ERROR("erro") }

    data class State(val mode: Mode = Mode.BASIC, val problem: Problem = Problem.NONE)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    /**
     * Teclas do controle virtual: códigos HID da página "Consumer" (o Linux traduz para KEY_* e o Android para
     * KEYCODE_* pelo arquivo .kl do dispositivo). Dois dispositivos virtuais, porque há aparelhos cujo Generic.kl
     * não tem os botões coloridos:
     * - dispositivo 1 usa o Generic.kl (setas, OK, voltar, início, menu, volume, mídia);
     * - dispositivo 2 se apresenta como um controle comum de TV box (vendor 0x005d / product 0x0001), cujo .kl
     *   costuma ter PROG_RED/GREEN/YELLOW/BLUE. Onde esse .kl não existe, o Android usa o Generic.kl, que no
     *   Android padrão também tem as cores.
     */
    enum class Key(val usage: Int, val dev: Int = 1) {
        UP(0x42), DOWN(0x43), LEFT(0x44), RIGHT(0x45), OK(0x41), BACK(0x224), HOME(0x223), MENU(0x40),
        PLAY_PAUSE(0xCD), NEXT(0xB5), PREV(0xB6), REWIND(0xB4), FORWARD(0xB3), CH_UP(0x9C), CH_DOWN(0x9D),
        VOL_UP(0xE9), VOL_DOWN(0xEA), MUTE(0xE2),
        RED(0x69, 2), GREEN(0x6A, 2), BLUE(0x6B, 2), YELLOW(0x6C, 2),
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
        if (hid == null) {
            // Sem controle virtual pronto: a tecla vai pelo modo básico agora (não espera o ADB conectar).
            BasicRemote.press(key, long)
            if (_state.value.mode != Mode.CONNECTING && System.currentTimeMillis() - lastTry > 60_000) connectNow()
            return
        }
        worker.execute {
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
                if (ok) return@execute
            }
            BasicRemote.press(key, long)  // o ADB sumiu de vez: pelo menos tenta do jeito básico
        }
    }

    /** Digita um texto no campo focado da TV (ex.: busca do YouTube). */
    fun type(text: String) {
        if (adb == null) { BasicRemote.type(text); return }
        worker.execute {
            runCatching {
                val safe = text.replace(" ", "%s").replace(Regex("[^\\p{L}\\p{N}%._@,!?:+-]"), "")
                if (safe.isNotEmpty()) ensureAdb().shell("input text '$safe'")
            }.onFailure { Log.w(TAG, "texto: ${it.message}"); dropAdb(); BasicRemote.type(text) }
        }
    }

    /** Tenta o modo completo já (a TV mostra o pedido de permissão na primeira vez). */
    fun connectNow() = worker.execute {
        lastTry = System.currentTimeMillis()
        // Testa a conexão com um "soltar tecla" (não faz nada na TV); se caiu (ex.: a TV dormiu), reconecta já,
        // para a primeira tecla de verdade não esperar a reconexão.
        val alive = hid?.let { h -> runCatching { h.write(report(1, 0)) }.isSuccess } ?: false
        if (alive) return@execute
        dropAdb()
        if (!adbPortOpen()) {
            Log.i(TAG, "ADB da TV desligado: modo básico")
            _state.value = State(Mode.BASIC, Problem.ADB_OFF)
            return@execute
        }
        runCatching { ensureHid() }.onFailure {
            Log.w(TAG, "conectar: ${it.message}")
            dropAdb()
            val denied = it is java.net.SocketTimeoutException || it.message?.contains("auth", ignoreCase = true) == true
            _state.value = State(Mode.BASIC, if (denied) Problem.DENIED else Problem.ERROR)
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
        // Tempo longo de leitura: na primeira vez a conexão espera alguém aceitar o pedido na TV.
        val d = Dadb.create("127.0.0.1", ADB_PORT, keyPair(), 5_000, 90_000)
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
        Log.i(TAG, "controle virtual pronto")
        return s
    }

    private fun dropHid() { runCatching { hid?.close() }; hid = null }
    private fun dropAdb() {
        dropHid(); runCatching { adb?.close() }; adb = null
        if (_state.value.mode != Mode.BASIC) _state.value = State(Mode.BASIC)
    }
}
