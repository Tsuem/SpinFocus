package com.spinfocus.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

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
        sp = ctx.applicationContext.getSharedPreferences("vinilo", Context.MODE_PRIVATE)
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
 * si la pantalla se apaga. Al terminar, avisa respetando auriculares y el modo de sonido.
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
                endAtWall = System.currentTimeMillis() + left
                endAt = SystemClock.elapsedRealtime() + left
                remainingMs = left.coerceAtMost(total())
                running = true
                schedule(ctx, endAt, phase)
            } else {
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
    fun tick(ctx: Context) {
        if (!running) return
        val left = endAt - SystemClock.elapsedRealtime()
        if (left <= 0L) {
            running = false
            cancel(ctx)
            alertPhaseEnd(ctx)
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
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(
            app,
            7,
            Intent(app, PomodoroReceiver::class.java).putExtra("finished", finished.name),
            flags,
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

/** Detecta si hay auriculares conectados por cable, USB o Bluetooth. */
private fun hasHeadphonesConnected(am: AudioManager): Boolean {
    val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    return outputs.any { device ->
        when (device.type) {
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLE_HEADSET -> true
            else -> false
        }
    }
}

/**
 * Aviso discreto al terminar una fase (sin notificación visual):
 * - Con auriculares: sonido únicamente por auriculares, sin vibración.
 * - Sin auriculares: respeta el modo del teléfono (Normal = sonido+vibración, Vibrar = solo vibrar, Silencio = nada).
 */
fun alertPhaseEnd(ctx: Context) {
    val app = ctx.applicationContext
    val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    if (hasHeadphonesConnected(am)) {
        // Solo sonido por el canal multimedia (va directo a los auriculares), sin vibrar
        playTone(app, useMediaStream = true)
        return
    }

    when (am.ringerMode) {
        AudioManager.RINGER_MODE_NORMAL -> {
            playTone(app, useMediaStream = false)
            vibrateGentle(app)
        }
        AudioManager.RINGER_MODE_VIBRATE -> {
            vibrateGentle(app)
        }
        AudioManager.RINGER_MODE_SILENT -> {
            // Silencio total: cero ruido y cero vibración
        }
    }
}

private fun playTone(ctx: Context, useMediaStream: Boolean) {
    try {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val ringtone = RingtoneManager.getRingtone(ctx, uri) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            ringtone.audioAttributes = AudioAttributes.Builder()
                .setUsage(
                    if (useMediaStream) AudioAttributes.USAGE_MEDIA
                    else AudioAttributes.USAGE_NOTIFICATION
                )
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        }
        ringtone.play()
    } catch (_: Exception) {
    }
}

private fun vibrateGentle(ctx: Context) {
    try {
        val pattern = longArrayOf(0L, 220L, 140L, 220L)
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(pattern, -1)
            }
        }
    } catch (_: Exception) {
    }
}

class PomodoroReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        alertPhaseEnd(ctx)
    }
}