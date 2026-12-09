package com.spinfocus.app

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.app.NotificationManagerCompat
import kotlin.math.min

/**
 * Servicio vacío a propósito: Android solo deja leer las sesiones de medios de otras apps
 * si tu app figura como "listener de notificaciones" habilitado en los ajustes.
 */
class MediaListenerService : NotificationListenerService()

data class NowPlaying(
    val hasSession: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val art: ImageBitmap? = null,
    val artColor: Color? = null,
    val playing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1f,
    val updatedAt: Long = 0L,
)

object MediaRepo {
    private const val YTM = "com.google.android.apps.youtube.music"

    var now by mutableStateOf(NowPlaying())
        private set
    var hasAccess by mutableStateOf(false)
        private set

    private var manager: MediaSessionManager? = null
    private var controller: MediaController? = null
    private var listening = false
    private var artKey = ""
    private var artCache: ImageBitmap? = null
    private var colorCache: Color? = null

    private val sessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { list -> pick(list ?: emptyList()) }

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() = select(null)
    }

    /** Llamar desde onStart de la Activity. */
    fun start(ctx: Context) {
        val app = ctx.applicationContext
        hasAccess = NotificationManagerCompat.getEnabledListenerPackages(app).contains(app.packageName)
        if (!hasAccess) {
            stop()
            now = NowPlaying()
            return
        }
        val comp = ComponentName(app, MediaListenerService::class.java)
        val mgr = app.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        manager = mgr
        try {
            if (!listening) {
                mgr.addOnActiveSessionsChangedListener(sessionsListener, comp)
                listening = true
            }
            pick(mgr.getActiveSessions(comp))
        } catch (e: SecurityException) {
            hasAccess = false
            stop()
        }
    }

    /** Llamar desde onStop de la Activity. */
    fun stop() {
        try {
            manager?.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (_: Exception) {
        }
        controller?.unregisterCallback(callback)
        controller = null
        listening = false
    }

    private fun pick(list: List<MediaController>) {
        select(list.firstOrNull { it.packageName == YTM } ?: list.firstOrNull())
    }

    private fun select(c: MediaController?) {
        val current = controller
        if (c != null && current != null && c.sessionToken == current.sessionToken) {
            publish()
            return
        }
        current?.unregisterCallback(callback)
        controller = c
        c?.registerCallback(callback)
        publish()
    }

    private fun publish() {
        val c = controller
        if (c == null) {
            now = NowPlaying()
            return
        }
        val m = c.metadata
        val s = c.playbackState
        val title = m?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: ""
        val artist = m?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: m?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: ""
        val bmp = m?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: m?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: m?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val key = "$title|$artist|${bmp?.width}x${bmp?.height}"
        if (key != artKey) {
            artKey = key
            prepareArt(bmp)
        }
        now = NowPlaying(
            hasSession = true,
            title = title,
            artist = artist,
            art = artCache,
            artColor = colorCache,
            playing = s?.state == PlaybackState.STATE_PLAYING,
            positionMs = s?.position ?: 0L,
            durationMs = m?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L,
            speed = s?.playbackSpeed ?: 1f,
            updatedAt = s?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
        )
    }

    /** Recorta la carátula a cuadrado, la achica (ahorra RAM) y saca el color promedio. */
    private fun prepareArt(src: Bitmap?) {
        if (src == null) {
            artCache = null
            colorCache = null
            return
        }
        val side = min(src.width, src.height)
        val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val art = Bitmap.createScaledBitmap(square, 400, 400, true)
        val tiny = Bitmap.createScaledBitmap(art, 8, 8, true)
        var r = 0L
        var g = 0L
        var b = 0L
        for (x in 0 until 8) {
            for (y in 0 until 8) {
                val p = tiny.getPixel(x, y)
                r += (p shr 16) and 0xFF
                g += (p shr 8) and 0xFF
                b += p and 0xFF
            }
        }
        colorCache = Color((r / 64).toInt(), (g / 64).toInt(), (b / 64).toInt())
        artCache = art.asImageBitmap()
    }

    fun playPause() {
        val c = controller ?: return
        if (now.playing) c.transportControls.pause() else c.transportControls.play()
    }

    fun next() {
        controller?.transportControls?.skipToNext()
    }

    fun prev() {
        controller?.transportControls?.skipToPrevious()
    }

    fun openYtm(ctx: Context) {
        ctx.packageManager.getLaunchIntentForPackage(YTM)?.let { ctx.startActivity(it) }
    }
}
