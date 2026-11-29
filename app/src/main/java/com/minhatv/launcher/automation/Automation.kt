package com.minhatv.launcher.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import com.minhatv.launcher.MainActivity
import com.minhatv.launcher.settings.Schedule
import com.minhatv.launcher.settings.Settings
import java.util.Calendar

/**
 * Despertador: um alarme RTC_WAKEUP (acorda a TV mesmo dormindo); ao disparar, liga a tela, abre o app
 * escolhido e agenda a próxima ocorrência.
 */
object Automation {
    private const val TAG = "Automation"
    private const val ALARM_ID = "__despertador"
    const val EXTRA_ID = "id"

    /** Reagenda tudo conforme a configuração atual. Seguro chamar sempre que algo muda. */
    fun reschedule(c: Context) {
        Settings.init(c)
        val cfg = Settings.value
        val am = c.getSystemService(AlarmManager::class.java)
        set(c, am, ALARM_ID, cfg.alarm)
    }

    private fun set(c: Context, am: AlarmManager, id: String, sch: Schedule) {
        val pi = pending(c, id)
        am.cancel(pi)
        if (!sch.enabled) return
        val at = next(sch) ?: return
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        Log.i(TAG, "agendado $id para ${java.util.Date(at)}")
    }

    private fun pending(c: Context, id: String): PendingIntent = PendingIntent.getBroadcast(
        c, id.hashCode(),
        Intent(c, AutomationReceiver::class.java).setAction("com.minhatv.AUTOMATION.$id").putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Próximo instante (ms) que bate com o horário e os dias, a partir de agora. */
    fun next(sch: Schedule, from: Calendar = Calendar.getInstance()): Long? {
        val cal = (from.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, sch.minute / 60); set(Calendar.MINUTE, sch.minute % 60)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        repeat(8) {
            if (cal.timeInMillis > from.timeInMillis + 1_000 && sch.days.has(cal.get(Calendar.DAY_OF_WEEK))) return cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return null
    }

    fun fire(c: Context, id: String) {
        Settings.init(c)
        val cfg = Settings.value
        if (id == ALARM_ID) {
            Log.i(TAG, "despertador")
            wakeScreen(c)
            val app = cfg.alarmApp?.let { pkg ->
                c.packageManager.getLeanbackLaunchIntentForPackage(pkg) ?: c.packageManager.getLaunchIntentForPackage(pkg)
            }
            val intent = (app ?: Intent(c, MainActivity::class.java)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { c.startActivity(intent) }.onFailure { Log.w(TAG, "abrir app: ${it.message}") }
        }
        reschedule(c)
    }

    /** Acende a tela (a TV liga junto pelo HDMI-CEC). */
    @Suppress("DEPRECATION")
    fun wakeScreen(c: Context) {
        val pm = c.getSystemService(PowerManager::class.java)
        if (pm.isInteractive) return
        pm.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
            "MinhaTV:acordar",
        ).acquire(10_000)
    }
}

class AutomationReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> Automation.reschedule(c)
            else -> intent.getStringExtra(Automation.EXTRA_ID)?.let { Automation.fire(c, it) }
        }
    }
}
