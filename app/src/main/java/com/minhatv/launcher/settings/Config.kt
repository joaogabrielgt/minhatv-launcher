package com.minhatv.launcher.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.util.Calendar

/**
 * Atalhos do controle. Cada um pode usar qualquer botão do controle da pessoa (não dá para saber se ele tem
 * botões coloridos, numéricos ou de apps); o botão escolhido fica em [Config] (0 = nenhum).
 */
enum class KeyAction(val label: String) {
    PANEL("Abrir o painel"),
    TV_TIMER("Timer da TV (+15 min)"),
    TV_OFF("Desligar a TV"),
}

/** Nome legível de um botão do controle. */
fun keyName(code: Int): String = when (code) {
    0 -> "Nenhum"
    android.view.KeyEvent.KEYCODE_PROG_BLUE -> "Azul"
    android.view.KeyEvent.KEYCODE_PROG_RED -> "Vermelho"
    android.view.KeyEvent.KEYCODE_PROG_GREEN -> "Verde"
    android.view.KeyEvent.KEYCODE_PROG_YELLOW -> "Amarelo"
    in android.view.KeyEvent.KEYCODE_0..android.view.KeyEvent.KEYCODE_9 -> "Número ${code - android.view.KeyEvent.KEYCODE_0}"
    android.view.KeyEvent.KEYCODE_CHANNEL_UP -> "Canal +"
    android.view.KeyEvent.KEYCODE_CHANNEL_DOWN -> "Canal −"
    else -> android.view.KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").replace('_', ' ')
        .lowercase().replaceFirstChar { it.uppercase() }
}

/** Dias da semana como máscara de bits (bit 0 = domingo … bit 6 = sábado). */
enum class Days(val mask: Int, val label: String) {
    ALL(0b1111111, "Todos os dias"),
    WEEKDAYS(0b0111110, "Segunda a sexta"),
    SUN_THU(0b0011111, "Domingo a quinta"),
    MON_SAT(0b1111110, "Segunda a sábado"),
    FRI_SAT(0b1100000, "Sexta e sábado"),
    WEEKEND(0b1000001, "Sábado e domingo");

    fun has(calendarDay: Int) = mask and (1 shl (calendarDay - 1)) != 0  // Calendar.SUNDAY = 1
    companion object { fun of(mask: Int) = entries.firstOrNull { it.mask == mask } ?: ALL }
}

/** Horário do despertador. [minute] = minutos desde 00:00. */
data class Schedule(val enabled: Boolean, val minute: Int, val days: Days)

data class Config(
    // Atalhos do controle (código da tecla; 0 = nenhum)
    val panelKey: Int = 0,
    val timerKey: Int = 0,
    val offKey: Int = 0,
    val keyToast: Boolean = true,
    // Desligamento da TV
    val warnBeforeMin: Int = 1,          // 0 = sem aviso
    val snoozeMin: Int = 15,
    // Despertador
    val alarm: Schedule = Schedule(false, 7 * 60, Days.WEEKDAYS),
    val alarmApp: String? = null,        // null = tela inicial
    // Tela inicial
    val weatherOn: Boolean = true,
    val cityName: String = "",
    val cityLat: Double? = null,
    val cityLon: Double? = null,
    val nightOn: Boolean = true,
    val nightFrom: Int = 22 * 60,
    val nightTo: Int = 6 * 60,
    val nightLevel: Int = 1,             // 0 leve, 1 média, 2 forte
    // Protetor de tela
    val saverWeather: Boolean = true,
    // Celular
    val phoneOn: Boolean = true,
    val phonePort: Int = 8080,
    val phonePinOn: Boolean = true,
    val phonePin: String = "",
    /** Mantém a TV "acordada por dentro" com a tela desligada, para o celular conseguir ligá-la. */
    val phoneWake: Boolean = true,
) {
    /** Qual atalho usa este botão (nulo = nenhum: o botão segue para o app). */
    fun keyAction(keyCode: Int): KeyAction? = when {
        keyCode == 0 -> null
        keyCode == panelKey -> KeyAction.PANEL
        keyCode == timerKey -> KeyAction.TV_TIMER
        keyCode == offKey -> KeyAction.TV_OFF
        else -> null
    }

    fun keyFor(a: KeyAction): Int = when (a) { KeyAction.PANEL -> panelKey; KeyAction.TV_TIMER -> timerKey; KeyAction.TV_OFF -> offKey }

    /** Põe o botão [code] no atalho [a] (tirando-o de outro atalho que o usasse). [code] = 0 remove. */
    fun withKey(a: KeyAction, code: Int): Config {
        fun keep(k: Int) = if (code != 0 && k == code) 0 else k
        val base = copy(panelKey = keep(panelKey), timerKey = keep(timerKey), offKey = keep(offKey))
        return when (a) {
            KeyAction.PANEL -> base.copy(panelKey = code)
            KeyAction.TV_TIMER -> base.copy(timerKey = code)
            KeyAction.TV_OFF -> base.copy(offKey = code)
        }
    }

    fun isNight(now: Calendar = Calendar.getInstance()): Boolean {
        if (!nightOn) return false
        val m = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)
        return if (nightFrom <= nightTo) m in nightFrom until nightTo else m >= nightFrom || m < nightTo
    }
}

/** Configuração do MinhaTV: um JSON nas preferências, exposto como StateFlow para a UI reagir. */
object Settings {
    private const val KEY = "config"
    private val _flow = MutableStateFlow(Config())
    val flow: StateFlow<Config> = _flow
    val value: Config get() = _flow.value
    private var loaded = false
    private var appContext: Context? = null
    private val listeners = mutableListOf<(Config) -> Unit>()

    fun init(c: Context) {
        if (loaded) return
        appContext = c.applicationContext
        val sp = c.getSharedPreferences("minhatv", Context.MODE_PRIVATE)
        var cfg = sp.getString(KEY, null)?.let { runCatching { fromJson(it) }.getOrNull() } ?: Config()
        if (cfg.phonePin.isEmpty()) cfg = cfg.copy(phonePin = newPin())
        _flow.value = cfg
        loaded = true
        save(cfg)
    }

    /** Avisado depois de cada mudança (o serviço religa o servidor do celular, reagenda alarmes etc.). */
    fun onChange(l: (Config) -> Unit) { listeners += l }

    fun update(change: (Config) -> Config) {
        val next = change(_flow.value)
        if (next == _flow.value) return
        _flow.value = next
        save(next)
        listeners.toList().forEach { runCatching { it(next) } }
    }

    fun newPin(): String = (1000..9999).random().toString()

    private fun save(c: Config) {
        appContext?.getSharedPreferences("minhatv", Context.MODE_PRIVATE)?.edit()?.putString(KEY, toJson(c))?.apply()
    }

    private fun Schedule.json() = JSONObject().put("on", enabled).put("min", minute).put("days", days.mask)
    private fun JSONObject.schedule(d: Schedule) =
        Schedule(optBoolean("on", d.enabled), optInt("min", d.minute), Days.of(optInt("days", d.days.mask)))

    private fun toJson(c: Config): String = JSONObject().apply {
        put("panelKey", c.panelKey); put("timerKey", c.timerKey); put("offKey", c.offKey)
        put("keyToast", c.keyToast)
        put("warn", c.warnBeforeMin); put("snooze", c.snoozeMin)
        put("alarm", c.alarm.json()); put("alarmApp", c.alarmApp ?: "")
        put("weather", c.weatherOn); put("city", c.cityName)
        c.cityLat?.let { put("lat", it) }; c.cityLon?.let { put("lon", it) }
        put("night", c.nightOn); put("nightFrom", c.nightFrom); put("nightTo", c.nightTo); put("nightLevel", c.nightLevel)
        put("saverWeather", c.saverWeather)
        put("phone", c.phoneOn); put("port", c.phonePort); put("pinOn", c.phonePinOn); put("pin", c.phonePin)
        put("phoneWake", c.phoneWake)
    }.toString()

    private fun fromJson(s: String): Config {
        val o = JSONObject(s)
        val d = Config()
        return Config(
            panelKey = o.optInt("panelKey", d.panelKey), timerKey = o.optInt("timerKey", d.timerKey), offKey = o.optInt("offKey", d.offKey),
            keyToast = o.optBoolean("keyToast", d.keyToast),
            warnBeforeMin = o.optInt("warn", d.warnBeforeMin), snoozeMin = o.optInt("snooze", d.snoozeMin),
            alarm = o.optJSONObject("alarm")?.schedule(d.alarm) ?: d.alarm,
            alarmApp = o.optString("alarmApp", "").ifEmpty { null },
            weatherOn = o.optBoolean("weather", d.weatherOn), cityName = o.optString("city", ""),
            cityLat = if (o.has("lat")) o.getDouble("lat") else null, cityLon = if (o.has("lon")) o.getDouble("lon") else null,
            nightOn = o.optBoolean("night", d.nightOn), nightFrom = o.optInt("nightFrom", d.nightFrom),
            nightTo = o.optInt("nightTo", d.nightTo), nightLevel = o.optInt("nightLevel", d.nightLevel),
            saverWeather = o.optBoolean("saverWeather", d.saverWeather),
            phoneOn = o.optBoolean("phone", d.phoneOn), phonePort = o.optInt("port", d.phonePort),
            phonePinOn = o.optBoolean("pinOn", d.phonePinOn), phonePin = o.optString("pin", ""),
            phoneWake = o.optBoolean("phoneWake", d.phoneWake),
        )
    }
}

fun formatMinute(m: Int) = "%02d:%02d".format(m / 60, m % 60)
