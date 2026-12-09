package com.spinfocus.app

import android.app.Activity
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Estado del modo stand by: se atenúa la pantalla cuando pasa un rato sin tocarla. */
object Standby {
    var dimmed by mutableStateOf(false)
        private set

    private var lastTouch = SystemClock.elapsedRealtime()

    /** Cualquier toque (o abrir la app) despierta la pantalla y reinicia la cuenta. */
    fun touch() {
        lastTouch = SystemClock.elapsedRealtime()
        dimmed = false
    }

    /** Se llama una vez por segundo. */
    fun check() {
        val limit = Prefs.dimAfterSec
        dimmed = limit > 0 && SystemClock.elapsedRealtime() - lastTouch >= limit * 1000L
    }
}

/** Anota cada toque sin consumirlo, para saber cuánto tiempo pasó sin uso. */
fun Modifier.standbyTouch(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
            Standby.touch()
        }
    }
}

/** Va al final de la pantalla principal: dibuja el stand by encima de todo. */
@Composable
fun StandbyLayer() {
    val activity = LocalContext.current as? Activity

    LaunchedEffect(Unit) {
        while (true) {
            Standby.check()
            delay(1000)
        }
    }

    // al cambiar de fase del pomodoro, la pantalla se despierta
    LaunchedEffect(Pomodoro.phase) { Standby.touch() }

    // brillo bajo mientras está atenuada; al despertar vuelve al brillo del sistema
    LaunchedEffect(Standby.dimmed) {
        val w = activity?.window ?: return@LaunchedEffect
        val lp = w.attributes
        lp.screenBrightness =
            if (Standby.dimmed) 0.08f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        w.attributes = lp
    }

    // desplazamiento imperceptible cada 60s para cuidar la pantalla
    var targetOffset by remember { mutableStateOf(IntOffset.Zero) }
    LaunchedEffect(Standby.dimmed) {
        if (Standby.dimmed) {
            while (true) {
                delay(60_000L)
                targetOffset = IntOffset(
                    x = Random.nextInt(-8, 9),
                    y = Random.nextInt(-6, 7),
                )
            }
        } else {
            targetOffset = IntOffset.Zero
        }
    }

    val shift by animateIntOffsetAsState(
        targetValue = targetOffset,
        animationSpec = tween(durationMillis = 2500, easing = LinearEasing),
        label = "pixelShift",
    )

    if (Standby.dimmed) {
        val np = MediaRepo.now
        val secs = (Pomodoro.remainingMs + 999) / 1000
        val time = "%02d:%02d".format(secs / 60, secs % 60)

        Box(
            Modifier.fillMaxSize().background(Color(0xFF050507))
                .pointerInput(Unit) { detectTapGestures { Standby.touch() } },
        ) {
            Box(
                Modifier.fillMaxSize().offset { shift }
            ) {
                BoxWithConstraints(
                    Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)
                ) {
                    val leftW = maxWidth * 0.46f
                    val disc = minOf(leftW, maxHeight)
                    Row(
                        Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                    ) {
                        Box(Modifier.width(leftW).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            Vinyl(disc, np.art, vinylColor(Prefs.vinylStyle, np.artColor), np.playing)
                        }
                        Column(
                            Modifier.weight(1f).fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                Pomodoro.phase.label,
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 18.sp,
                            )
                            Text(
                                time,
                                color = Color.White.copy(alpha = 0.6f),
                                fontSize = 100.sp,
                                fontWeight = FontWeight.Light,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
                StandbyClock(Modifier.align(Alignment.TopEnd).padding(top = 14.dp, end = 28.dp))
            }
        }
    }
}

@Composable
private fun StandbyClock(modifier: Modifier = Modifier) {
    val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm") }
    var text by remember { mutableStateOf(java.time.LocalDateTime.now().format(fmt)) }
    LaunchedEffect(Unit) {
        while (true) {
            text = java.time.LocalDateTime.now().format(fmt)
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50L)
        }
    }
    Text(
        text,
        color = Color.White.copy(alpha = 0.40f),
        fontSize = 20.sp,
        fontWeight = FontWeight.Light,
        modifier = modifier,
    )
}