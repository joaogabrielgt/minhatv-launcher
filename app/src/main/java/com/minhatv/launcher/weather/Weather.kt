package com.minhatv.launcher.weather

import android.util.Log
import com.minhatv.launcher.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class WeatherNow(val temp: Double, val code: Int, val max: Double, val min: Double, val isDay: Boolean) {
    val icon: String get() = iconFor(code, isDay)
    val label: String get() = labelFor(code)
}

data class Place(val name: String, val lat: Double, val lon: Double)

/** Clima pelo Open-Meteo (gratuito, sem chave). Atualiza a cada 30 min enquanto o app estiver vivo. */
object Weather {
    private const val TAG = "Weather"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _now = MutableStateFlow<WeatherNow?>(null)
    val now: StateFlow<WeatherNow?> = _now
    private var job: Job? = null
    private var lastFetch = 0L
    private var lastPlace: Pair<Double, Double>? = null

    fun start() {
        if (job?.isActive == true) return
        job = scope.launch {
            while (isActive) {
                refreshIfStale()
                delay(5 * 60_000L)
            }
        }
    }

    /** Busca de novo se passou meia hora ou se a cidade mudou. */
    fun refreshIfStale(force: Boolean = false) {
        val c = Settings.value
        val lat = c.cityLat ?: return
        val lon = c.cityLon ?: return
        val place = lat to lon
        if (!force && place == lastPlace && System.currentTimeMillis() - lastFetch < 30 * 60_000L) return
        scope.launch {
            runCatching { fetch(lat, lon) }
                .onSuccess { _now.value = it; lastFetch = System.currentTimeMillis(); lastPlace = place }
                .onFailure { Log.w(TAG, "clima: ${it.message}") }
        }
    }

    private fun fetch(lat: Double, lon: Double): WeatherNow {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code,is_day&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1"
        val o = JSONObject(get(url))
        val cur = o.getJSONObject("current")
        val daily = o.getJSONObject("daily")
        return WeatherNow(
            temp = cur.getDouble("temperature_2m"),
            code = cur.getInt("weather_code"),
            max = daily.getJSONArray("temperature_2m_max").getDouble(0),
            min = daily.getJSONArray("temperature_2m_min").getDouble(0),
            isDay = cur.optInt("is_day", 1) == 1,
        )
    }

    /** Procura uma cidade pelo nome (ex.: "Curitiba"). */
    suspend fun search(name: String): List<Place> = withContext(Dispatchers.IO) {
        val url = "https://geocoding-api.open-meteo.com/v1/search?count=5&language=pt&format=json&name=" +
            URLEncoder.encode(name.trim(), "UTF-8")
        val arr = JSONObject(get(url)).optJSONArray("results") ?: return@withContext emptyList()
        (0 until arr.length()).map { i ->
            val r = arr.getJSONObject(i)
            val extra = listOfNotNull(r.optString("admin1").ifEmpty { null }, r.optString("country_code").ifEmpty { null })
            Place(
                (listOf(r.getString("name")) + extra).joinToString(", "),
                r.getDouble("latitude"), r.getDouble("longitude"),
            )
        }
    }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8_000; conn.readTimeout = 8_000
        conn.setRequestProperty("User-Agent", "MinhaTV-launcher")
        return conn.inputStream.bufferedReader().use { it.readText() }.also { conn.disconnect() }
    }
}

// Códigos WMO usados pelo Open-Meteo.
private fun iconFor(code: Int, day: Boolean): String = when (code) {
    0 -> if (day) "☀️" else "🌙"
    1, 2 -> if (day) "🌤️" else "☁️"
    3 -> "☁️"
    45, 48 -> "🌫️"
    in 51..57 -> "🌦️"
    in 61..67, in 80..82 -> "🌧️"
    in 71..77, 85, 86 -> "❄️"
    in 95..99 -> "⛈️"
    else -> "🌡️"
}

private fun labelFor(code: Int): String = when (code) {
    0 -> "Céu limpo"
    1 -> "Poucas nuvens"
    2 -> "Parcialmente nublado"
    3 -> "Nublado"
    45, 48 -> "Neblina"
    in 51..57 -> "Garoa"
    in 61..67 -> "Chuva"
    in 71..77, 85, 86 -> "Neve"
    in 80..82 -> "Pancadas de chuva"
    in 95..99 -> "Tempestade"
    else -> ""
}
