package com.minhatv.launcher.remote

import android.content.Context
import android.util.Log
import com.minhatv.launcher.automation.Automation
import com.minhatv.launcher.panel.TvTimer
import com.minhatv.launcher.settings.Settings
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import kotlin.concurrent.thread

/**
 * Controle pelo celular: servidor HTTP mínimo na rede de casa. Serve a página (assets/phone.html)
 * e uma API JSON. Com PIN ligado, toda chamada à API precisa do cabeçalho X-Pin.
 */
object PhoneServer {
    private const val TAG = "PhoneServer"
    @Volatile private var server: ServerSocket? = null
    private var port = 0
    /** Porta em que o servidor conseguiu abrir (pode ser outra se a escolhida estiver ocupada). */
    @Volatile private var boundPort = 0
    private lateinit var app: Context
    private var listening = false

    /** Liga o servidor e passa a acompanhar os Ajustes. Pode ser chamado pela tela inicial e pelo serviço. */
    @Synchronized
    fun init(c: Context) {
        TvRemote.init(c)
        apply(c)
        if (!listening) { listening = true; Settings.onChange { apply(app) } }
    }

    /** Liga, desliga ou troca de porta conforme a configuração. */
    @Synchronized
    fun apply(c: Context) {
        app = c.applicationContext
        val cfg = Settings.value
        if (!cfg.phoneOn) { stop(); return }
        if (port == cfg.phonePort) return  // já ligado (ou ligando) nesta porta
        stop()
        val wanted = cfg.phonePort
        port = wanted
        thread(name = "phone-server", isDaemon = true) {
            // Se a porta escolhida estiver ocupada por outro app, tenta as próximas.
            val s = (wanted until wanted + 5).firstNotNullOfOrNull { p ->
                runCatching { ServerSocket().apply { reuseAddress = true; bind(java.net.InetSocketAddress(p)) } }
                    .onFailure { Log.w(TAG, "não abriu a porta $p: ${it.message}") }.getOrNull()
            } ?: return@thread
            synchronized(this) { if (port != wanted || !Settings.value.phoneOn) { s.close(); return@thread }; server = s }
            boundPort = s.localPort
            Log.i(TAG, "ouvindo na porta $boundPort")
            loop(s)
        }
    }

    @Synchronized
    fun stop() { runCatching { server?.close() }; server = null; port = 0; boundPort = 0 }

    /** Endereço para digitar no celular (IPv4 da box na rede local). */
    fun address(): String? {
        val ip = runCatching {
            NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull() ?: return null
        return "http://$ip:${boundPort.takeIf { it > 0 } ?: Settings.value.phonePort}"
    }

    private fun loop(s: ServerSocket) {
        while (!s.isClosed) {
            val sock = runCatching { s.accept() }.getOrNull() ?: break
            thread(isDaemon = true) { runCatching { serve(sock) }.onFailure { Log.w(TAG, "req: ${it.message}") }; runCatching { sock.close() } }
        }
    }

    /**
     * Conexão persistente (keep-alive): o celular reaproveita a mesma conexão para várias teclas, sem abrir
     * uma conexão TCP nova a cada toque (era boa parte do atraso).
     */
    private fun serve(sock: Socket) {
        sock.soTimeout = 30_000
        sock.tcpNoDelay = true
        val input = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
        val out = sock.getOutputStream()
        while (!sock.isClosed) {
            val keep = runCatching { handle(input, out) }.getOrElse { false }
            if (!keep) break
        }
    }

    /** Atende um pedido; devolve false quando a conexão deve ser fechada. */
    private fun handle(input: BufferedReader, out: java.io.OutputStream): Boolean {
        val requestLine = input.readLine() ?: return false
        val headers = HashMap<String, String>()
        while (true) {
            val line = input.readLine() ?: break
            if (line.isEmpty()) break
            val i = line.indexOf(':')
            if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
        }
        val parts = requestLine.split(" ")
        if (parts.size < 2) return false
        // Corpo (não usamos, mas precisa ser lido para o próximo pedido começar no lugar certo).
        val bodyLen = headers["content-length"]?.toIntOrNull() ?: 0
        if (bodyLen > 0) { val buf = CharArray(bodyLen); var r = 0; while (r < bodyLen) { val n = input.read(buf, r, bodyLen - r); if (n < 0) break; r += n } }
        val keepAlive = headers["connection"]?.lowercase() != "close"
        handleRequest(parts[0], parts[1], headers, out, keepAlive)
        return keepAlive
    }

    private fun handleRequest(method: String, target: String, headers: Map<String, String>, out: java.io.OutputStream, keepAlive: Boolean) {
        val (path, query) = target.split("?", limit = 2).let { it[0] to (it.getOrNull(1) ?: "") }
        val q = query.split("&").filter { it.contains("=") }.associate {
            val (k, v) = it.split("=", limit = 2); k to URLDecoder.decode(v, "UTF-8")
        }
        fun send(code: Int, type: String, body: ByteArray, cache: String = "no-store") {
            val status = when (code) { 200 -> "OK"; 401 -> "Unauthorized"; 404 -> "Not Found"; else -> "Bad Request" }
            out.write(("HTTP/1.1 $code $status\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\n" +
                "Cache-Control: $cache\r\nConnection: ${if (keepAlive) "keep-alive" else "close"}\r\n\r\n").toByteArray())
            out.write(body); out.flush()
        }
        fun json(code: Int, o: Any) = send(code, "application/json; charset=utf-8", o.toString().toByteArray())
        fun asset(name: String) = app.assets.open(name).use { it.readBytes() }
        val day = "public, max-age=86400"

        // Arquivos do app do celular (PWA) — sem PIN: não controlam nada.
        if (method == "GET") when (path) {
            "/", "/index.html" -> return send(200, "text/html; charset=utf-8", asset("phone.html"), "no-cache")
            "/manifest.webmanifest" -> return send(200, "application/manifest+json", asset("manifest.webmanifest"), "no-cache")
            "/sw.js" -> return send(200, "text/javascript; charset=utf-8", asset("sw.js"), "no-cache")
            "/outfit.ttf" -> return send(200, "font/ttf", app.resources.openRawResource(com.minhatv.launcher.R.font.outfit).use { it.readBytes() }, day)
            "/icon-192.png" -> return send(200, "image/png", AppIcons.pwaIcon(192), day)
            "/icon-512.png" -> return send(200, "image/png", AppIcons.pwaIcon(512), day)
            "/apple-touch-icon.png" -> return send(200, "image/png", AppIcons.pwaIcon(180), day)
            "/appicon" -> {
                val png = AppIcons.appArt(app, q["pkg"] ?: "") ?: return json(404, JSONObject())
                return send(200, "image/png", png, day)
            }
        }
        if (!path.startsWith("/api/")) { json(404, JSONObject().put("erro", "não encontrado")); return }
        val cfg = Settings.value
        if (cfg.phonePinOn && headers["x-pin"] != cfg.phonePin) { json(401, JSONObject().put("erro", "PIN")); return }
        if (path != "/api/key") Log.i(TAG, "$path ${TvRemote.state.value}")

        when (path) {
            "/api/state" -> Unit
            "/api/tv" -> {
                when {
                    q["off"] == "1" -> TvTimer.sleepNow()
                    q["on"] == "1" -> Automation.wakeScreen(app)
                }
                q["timer"]?.toIntOrNull()?.let { TvTimer.set(it) }
            }
            // ---- controle da TV ----
            "/api/key" -> {
                val k = TvRemote.Key.entries.firstOrNull { it.name == q["k"] } ?: return json(400, JSONObject())
                TvRemote.press(k, long = q["long"] == "1")
                return json(200, JSONObject().put("ok", true))   // rápido: sem esperar estado
            }
            "/api/text" -> { TvRemote.type(q["t"] ?: ""); return json(200, JSONObject().put("ok", true)) }
            "/api/remote_connect" -> { TvRemote.connectNow(); return json(200, JSONObject().put("ok", true)) }
            "/api/apps" -> return json(200, appsJson())
            "/api/launch" -> {
                val pkg = q["pkg"] ?: return json(400, JSONObject())
                val pm = app.packageManager
                val intent = pm.getLeanbackLaunchIntentForPackage(pkg) ?: pm.getLaunchIntentForPackage(pkg) ?: return json(404, JSONObject())
                Automation.wakeScreen(app)
                runCatching { app.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                return json(200, JSONObject().put("ok", true))
            }
            else -> return json(404, JSONObject())
        }
        json(200, stateJson())
    }

    /** Apps da TV: favoritos primeiro (na ordem da tela inicial), depois os outros em ordem alfabética. */
    private fun appsJson(): JSONObject {
        val all = com.minhatv.launcher.Apps.loadAll(app)
        val favs = com.minhatv.launcher.Apps.favorites(app, all)
        val rest = all.filter { a -> favs.none { it.packageName == a.packageName } }
        fun list(l: List<com.minhatv.launcher.AppEntry>) = JSONArray().apply {
            l.forEach { put(JSONObject().put("pkg", it.packageName).put("label", it.label).put("banner", it.banner != null)) }
        }
        return JSONObject().put("favorites", list(favs)).put("others", list(rest))
    }

    private fun stateJson(): JSONObject = JSONObject().apply {
        put("tvTimer", TvTimer.minutesLeft())
        put("tvOn", app.getSystemService(android.os.PowerManager::class.java).isInteractive)
        val r = TvRemote.state.value
        put("remote", r.mode.id)
        put("problem", r.problem.id)
        put("service", com.minhatv.launcher.panel.RemoteKeyService.instance != null)
        put("basicKeys", JSONArray().apply { BasicRemote.supported().forEach { put(it.name) } })
        put("pinOn", Settings.value.phonePinOn)
    }
}
