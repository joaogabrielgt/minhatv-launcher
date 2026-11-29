package com.minhatv.launcher.panel

import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Timer de desligar a TV. Vive enquanto o processo do app viver. */
object TvTimer {
    private const val TAG = "TvTimer"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _offAt = MutableStateFlow<Long?>(null)
    /** Momento (epoch ms) em que a TV vai desligar; nulo = sem timer. */
    val offAt: StateFlow<Long?> = _offAt
    private var job: Job? = null

    /** Degraus do timer (minutos) no painel, nos Ajustes e no celular. */
    val STEPS = listOf(0, 15, 30, 45, 60, 90, 120, 180)

    /** Minutos que faltam (arredondado para cima); 0 = sem timer. */
    fun minutesLeft(): Int = _offAt.value?.let { ((it - System.currentTimeMillis()) / 60_000L).toInt() + 1 } ?: 0

    /** Desliga a TV (com a animação de despedida) daqui a [minutes] minutos; 0 cancela. */
    fun set(minutes: Int) {
        job?.cancel()
        if (minutes <= 0) { _offAt.value = null; return }
        val at = System.currentTimeMillis() + minutes * 60_000L
        _offAt.value = at
        job = scope.launch {
            delay(at - System.currentTimeMillis())
            _offAt.value = null
            Log.i(TAG, "timer da TV: desligando")
            sleepNow()
        }
    }

    /** Desliga a TV agora, com a animação (precisa do serviço de acessibilidade). */
    fun sleepNow() {
        Handler(Looper.getMainLooper()).post { RemoteKeyService.instance?.sleepWithAnimation() }
    }
}
