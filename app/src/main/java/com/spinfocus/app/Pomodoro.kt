package com.spinfocus.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat

/** Ajustes que se guardan en el teléfono. */
object Prefs {
    private lateinit var sp: SharedPreferences

    var focusMin by mutableStateOf(25)
        private set
    var shortMin by mutableStateOf(5)
        private set
    var longMin by mutableStateOf(15)
        private set
    var cycles by mutableStateOf(4)
        private set
    var vinylStyle by mutableStateOf(0)
        private set
    var keepScreenOn by mutableStateOf(true)
        private set

    /** Segundos sin tocar la pantalla antes de atenuarla (0 = nunca). */
    var dimAfterSec by mutableStateOf(120)
        private set

    fun init(ctx: Context) {
        if (::sp.isInitialized) return
        sp = ctx.applicationContext.getSharedPreferences("vinyl", Context.MODE_PRIVATE)
        focusMin = sp.getInt("focus", 25)
        shortMin = sp.getInt("short", 5)
        longMin = sp.getInt("long", 15)
        cycles = sp.getInt("cycles", 4)
        vinylStyle = sp.getInt("vinyl", 0)
        keepScreenOn = sp.getBoolean("keepOn", true)
        dimAfterSec = sp.getInt("dim", 120)
    }

    fun setFocus(v: Int) {
        focusMin = v.coerceIn(1, 180)
        sp.edit().putInt("focus", focusMin).apply()
    }

    fun setShort(v: Int) {
        shortMin = v.coerceIn(1, 60)
        sp.edit().putInt("short", shortMin).apply()
    }

    fun setLong(v: Int) {
        longMin = v.coerceIn(1, 90)
        sp.edit().putInt("long", longMin).apply()
    }

    fun updateCycles(v: Int) {
        cycles = v.coerceIn(2, 8)
        sp.edit().putInt("cycles", cycles).apply()
    }

    fun setVinyl(v: Int) {
        vinylStyle = v
        sp.edit().putInt("vinyl", v).apply()
    }

    fun setKeepScreen(v: Boolean) {
        keepScreenOn = v
        sp.edit().putBoolean("keepOn", v).apply()
    }

    fun updateDimAfter(v: Int) {
        dimAfterSec = v.coerceIn(0, 600)
        sp.edit().putInt("dim", dimAfterSec).apply()
    }
}

enum class Phase(val label: String) {
    FOCUS("Focus Mode"),
    SHORT("Short Break"),
    LONG("Long Break"),
}

/**
 * El tiempo se calcula contra una hora de fin (no restando segundos), así no se desfasa
 * si la pantalla se apaga. Al terminar, la alarma avisa aunque la app esté en segundo plano.
 *
 * El estado (fase, si está corriendo, hora de fin y focos completados) se guarda cada vez que
 * cambia, así que si Android cierra la app el reloj se recupera al volver a abrirla.
 */
object Pomodoro {
    var phase by mutableStateOf(Phase.FOCUS)
        private set
    var running by mutableStateOf(false)
        private set
    var remainingMs by mutableStateOf(25 * 60_000L)
        private set
    var doneFocus by mutableStateOf(0)
        private set

    private var endAt = 0L      // hora de fin según SystemClock.elapsedRealtime (para contar)
    private var endAtWall = 0L  // la misma hora de fin, con el reloj de pared (para guardar)
    private var restored = false
    private lateinit var store: SharedPreferences

    fun total(p: Phase = phase): Long = 60_000L * when (p) {
        Phase.FOCUS -> Prefs.focusMin
        Phase.SHORT -> Prefs.shortMin
        Phase.LONG -> Prefs.longMin
    }

    /** Recupera el estado guardado. Llamar una vez, después de Prefs.init. */
    fun restore(ctx: Context) {
        if (restored) return
        restored = true
        store = ctx.applicationContext.getSharedPreferences("vinilo_pomodoro", Context.MODE_PRIVATE)

        if (!store.contains("phase")) {
            remainingMs = total()
            return
        }
        phase = runCatching { Phase.valueOf(store.getString("phase", "FOCUS") ?: "FOCUS") }
            .getOrDefault(Phase.FOCUS)
        doneFocus = store.getInt("done", 0)

        if (store.getBoolean("running", false)) {
            val left = store.getLong("endWall", 0L) - System.currentTimeMillis()
            if (left > 0L) {
                // seguía corriendo: se retoma donde iba
                endAtWall = System.currentTimeMillis() + left
                endAt = SystemClock.elapsedRealtime() + left
                remainingMs = left.coerceAtMost(total())
                running = true
                schedule(ctx, endAt, phase) // por si el sistema borró la alarma
            } else {
                // terminó mientras la app estaba cerrada: la alarma ya avisó, queda lista la fase siguiente
                running = false
                advance(true)
            }
        } else {
            running = false
            remainingMs = store.getLong("remaining", total()).coerceIn(1L, total())
        }
        persist()
    }

    /** Si el reloj está detenido, refleja los ajustes nuevos. */
    fun refreshIdle() {
        if (!running) {
            remainingMs = total()
            persist()
        }
    }

    fun toggle(ctx: Context) {
        if (running) {
            remainingMs = (endAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            running = false
            cancel(ctx)
        } else {
            if (remainingMs <= 0L) remainingMs = total()
            endAt = SystemClock.elapsedRealtime() + remainingMs
            endAtWall = System.currentTimeMillis() + remainingMs
            running = true
            schedule(ctx, endAt, phase)
        }
        persist()
    }

    fun reset(ctx: Context) {
        running = false
        cancel(ctx)
        remainingMs = total()
        persist()
    }

    /** Salta a la fase siguiente (sin contar el foco como completado). */
    fun skip(ctx: Context) {
        running = false
        cancel(ctx)
        advance(false)
    }

    /** Llamar seguido (cada ~250 ms) desde la pantalla. */
    fun tick() {
        if (!running) return
        val left = endAt - SystemClock.elapsedRealtime()
        if (left <= 0L) {
            running = false
            advance(true)
        } else {
            remainingMs = left
        }
    }

    private fun advance(counted: Boolean) {
        if (phase == Phase.FOCUS) {
            if (counted) doneFocus += 1
            phase = if (counted && doneFocus % Prefs.cycles == 0) Phase.LONG else Phase.SHORT
        } else {
            phase = Phase.FOCUS
        }
        remainingMs = total()
        persist()
    }

    private fun persist() {
        if (!::store.isInitialized) return
        store.edit()
            .putString("phase", phase.name)
            .putBoolean("running", running)
            .putLong("endWall", endAtWall)
            .putLong("remaining", remainingMs)
            .putInt("done", doneFocus)
            .apply()
    }

    private fun pending(ctx: Context, finished: Phase): PendingIntent {
        val app = ctx.applicationContext
        return PendingIntent.getBroadcast(
            app,
            7,
            Intent(app, PomodoroReceiver::class.java).putExtra("finished", finished.name),
            PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun schedule(ctx: Context, at: Long, finished: Phase) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, pending(ctx, finished))
    }

    private fun cancel(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(ctx, phase))
    }
}

class PomodoroReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val finished = intent.getStringExtra("finished") ?: "FOCUS"
        val title: String
        val body: String
        if (finished == "FOCUS") {
            title = "Focus finished"
            body = "Time to take a short break."
        } else {
            title = "Break finished"
            body = "Let's get back to focus."
        }

        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel("pomodoro", "Pomodoro", NotificationManager.IMPORTANCE_HIGH)
            ch.enableVibration(true)
            nm.createNotificationChannel(ch)
        }

        val open = PendingIntent.getActivity(
            ctx,
            0,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, "pomodoro")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()
        nm.notify(1, n)
    }
}