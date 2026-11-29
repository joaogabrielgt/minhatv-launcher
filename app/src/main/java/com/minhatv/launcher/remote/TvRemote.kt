package com.minhatv.launcher.remote

import android.content.Context
import android.util.Log
import dadb.AdbKeyPair
import dadb.AdbShellStream
import dadb.Dadb
import java.io.File
import java.util.concurrent.Executors

/**
 * Controle da TV pelo celular.
 *
 * Apps comuns não podem simular teclas no Android. A saída: o app se conecta ao ADB da própria box
 * (127.0.0.1:5555, a depuração por rede já ligada) e roda o comando `hid` do sistema, que cria um
 * "controle remoto" virtual (uhid). Cada tecla vira um relatório HID — chega na hora, como um controle
 * Bluetooth. Na primeira vez o Android pergunta na TV se permite a depuração ("Sempre permitir").
 *
 * Volume também vai pelo controle virtual: assim segue o mesmo caminho do controle de verdade (HDMI-CEC).
 */
object TvRemote {
    private const val TAG = "TvRemote"
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "tv-remote").apply { isDaemon = true } }
    private lateinit var app: Context
    @Volatile private var adb: Dadb? = null
    @Volatile private var hid: AdbShellStream? = null
    @Volatile var status: String = "desconectado"
        private set

    /**
     * Teclas do controle virtual: códigos HID da página "Consumer" (o Linux traduz para KEY_* e o Android para
     * KEYCODE_* pelo arquivo .kl do dispositivo). Dois dispositivos virtuais, porque nenhum .kl desta box tem tudo:
     * - dispositivo 1 usa o Generic.kl (setas, OK, voltar, início, menu, volume, mídia) — mas ele NÃO tem as cores;
     * - dispositivo 2 finge ser o controle de verdade (vendor 0x005d / product 0x0001) para usar o .kl dele,
     *   que tem PROG_RED/GREEN/YELLOW/BLUE (mas não tem play/pause nem menu).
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

    fun init(c: Context) { app = c.applicationContext }

    /** Aperta (e solta) uma tecla. [long] = segura ~0,8 s (ex.: menu do app com OK longo). */
    fun press(key: Key, long: Boolean = false) = worker.execute {
        // Duas tentativas: se o ADB/hid caiu (ex.: box dormiu), reconecta e tenta de novo.
        repeat(2) { attempt ->
            val ok = runCatching {
                val t0 = System.nanoTime()
                val h = ensureHid()
                if (long) {
                    h.write(report(key.dev, key.usage))
                    Thread.sleep(800)
                    h.write(report(key.dev, 0))
                } else {
                    h.write(report(key.dev, key.usage) + report(key.dev, 0))  // aperta e solta numa mensagem só
                }
                Log.d(TAG, "tecla $key em ${(System.nanoTime() - t0) / 1_000_000} ms")
            }.onFailure { Log.w(TAG, "tecla $key (tentativa ${attempt + 1}): ${it.message}"); dropAdb() }.isSuccess
            if (ok) return@execute
        }
    }

    /** Digita um texto no campo focado da TV (ex.: busca do YouTube). */
    fun type(text: String) = worker.execute {
        runCatching {
            val safe = text.replace(" ", "%s").replace(Regex("[^\\p{L}\\p{N}%._@,!?:+-]"), "")
            if (safe.isNotEmpty()) ensureAdb().shell("input text '$safe'")
        }.onFailure { Log.w(TAG, "texto: ${it.message}"); dropAdb() }
    }

    /** Conecta já (a TV mostra o pedido de permissão na primeira vez). */
    fun connectNow() = worker.execute {
        // Testa a conexão com um "soltar tecla" (não faz nada na TV); se caiu (ex.: a box dormiu), reconecta já,
        // para a primeira tecla de verdade não esperar a reconexão.
        val alive = hid?.let { h -> runCatching { h.write(report(1, 0)) }.isSuccess } ?: false
        if (!alive) {
            dropAdb()
            runCatching { ensureHid() }.onFailure { Log.w(TAG, "conectar: ${it.message}") }
        }
    }

    // ---------- ADB local ----------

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
        status = "conectando (aceite o pedido na TV)"
        // Tempo longo de leitura: na primeira vez a conexão espera alguém aceitar o pedido na TV.
        val d = Dadb.create("127.0.0.1", 5555, keyPair(), 5_000, 90_000)
        d.shell("echo ok")   // força a autenticação agora
        adb = d
        status = "conectado"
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
        Log.i(TAG, "controle virtual pronto")
        return s
    }

    private fun dropHid() { runCatching { hid?.close() }; hid = null }
    private fun dropAdb() { dropHid(); runCatching { adb?.close() }; adb = null; status = "desconectado" }
}
