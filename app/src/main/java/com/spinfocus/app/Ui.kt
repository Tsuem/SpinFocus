package com.spinfocus.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private val Ink = Color(0xFF0C0C10)
private val Mint = Color(0xFF8FE3B0)

/** 0 negro, 1 rojo, 2 amarillo, 3 azul, 4 toma el color de la carátula. */
fun vinylColor(style: Int, art: Color?): Color = when (style) {
    0 -> Color(0xFF131316)
    1 -> Color(0xFFB3261E)
    2 -> Color(0xFFE2B007)
    3 -> Color(0xFF1F5FBF)
    else -> if (art != null) lerp(art, Color.Black, 0.25f) else Color(0xFF131316)
}

// ───────────────────────── Pantalla principal ─────────────────────────

@Composable
fun VinyloScreen() {
    val ctx = LocalContext.current
    val view = LocalView.current
    SideEffect { view.keepScreenOn = Prefs.keepScreenOn }

    val np = MediaRepo.now
    var showSettings by remember { mutableStateOf(false) }
    BackHandler(showSettings) { showSettings = false }

    // Reloj del pomodoro
    LaunchedEffect(Unit) {
        while (true) {
            Pomodoro.tick(ctx)
            delay(250)
        }
    }

    // Progreso de la canción (solo se actualiza mientras suena)
    var clock by remember { mutableStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(np.playing) {
        if (np.playing) {
            while (true) {
                clock = SystemClock.elapsedRealtime()
                delay(500)
            }
        }
    }
    val pos = if (np.playing) {
        np.positionMs + ((clock - np.updatedAt).coerceAtLeast(0L) * np.speed).toLong()
    } else {
        np.positionMs
    }
    val songProgress = if (np.durationMs > 0) pos.toFloat() / np.durationMs else 0f

    val tint by animateColorAsState(np.artColor ?: Color(0xFF3B3350), tween(700), label = "tint")
    val top = lerp(Ink, lerp(tint, Color.Black, 0.3f), 0.55f)

    Box(Modifier.fillMaxSize().standbyTouch().background(Brush.verticalGradient(listOf(top, Ink)))) {
        // Horizontal: a la izquierda el vinilo con la música abajo; a la derecha el pomodoro, bien grande
        BoxWithConstraints(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)
        ) {
            val leftW = maxWidth * 0.46f
            val disc = minOf(leftW, maxHeight - 128.dp)
            Row(
                Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp),
            ) {
                Column(
                    Modifier.width(leftW).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Vinyl(disc, np.art, vinylColor(Prefs.vinylStyle, np.artColor), np.playing && !Standby.dimmed)
                    TrackBlock(np, songProgress) {
                        if (!MediaRepo.hasAccess) {
                            openSystem(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        } else if (!np.hasSession) {
                            MediaRepo.openYtm(ctx)
                        }
                    }
                    MusicControls(np)
                }
                Column(
                    Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    PomodoroPanel(ctx)
                }
            }
            ClockLabel(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 4.dp))
            Box(Modifier.align(Alignment.BottomEnd)) {
                RoundBtn(G.SETTINGS, { showSettings = true }, 40.dp, Color.White.copy(alpha = 0.10f), Color.White)
            }
        }
        if (showSettings) SettingsPanel { showSettings = false }
        StandbyLayer()
    }
}

private fun openSystem(ctx: Context, action: String) {
    try {
        ctx.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
    }
}

// ───────────────────────── Pomodoro ─────────────────────────

@Composable
fun PomodoroPanel(ctx: Context) {
    val secs = (Pomodoro.remainingMs + 999) / 1000
    val text = "%02d:%02d".format(secs / 60, secs % 60)
    val total = Pomodoro.total()
    val progress = if (total > 0) 1f - Pomodoro.remainingMs.toFloat() / total else 0f
    val accent = if (Pomodoro.phase == Phase.FOCUS) Color.White else Mint
    val filled = if (Pomodoro.phase == Phase.LONG) Prefs.cycles else Pomodoro.doneFocus % Prefs.cycles
    val isPaused = !Pomodoro.running && Pomodoro.remainingMs < Pomodoro.total()
    val label = when {
        Pomodoro.running -> "Pause"
        Pomodoro.phase == Phase.FOCUS -> if (isPaused) "Resume focus" else "Start focus"
        else -> if (isPaused) "Resume break" else "Start break"
    }
    val soft = Color.White.copy(alpha = 0.10f)

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            Pomodoro.phase.label, color = accent.copy(alpha = 0.85f),
            fontSize = 18.sp, fontWeight = FontWeight.Medium,
        )
        Text(
            text, color = Color.White, fontSize = 100.sp, fontWeight = FontWeight.Light,
            maxLines = 1, softWrap = false,
        )
        Spacer(Modifier.height(6.dp))
        Bar(progress, accent, Modifier.width(220.dp))
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(Prefs.cycles) { i ->
                Box(
                    Modifier.size(9.dp).clip(CircleShape)
                        .background(if (i < filled) accent else Color.White.copy(alpha = 0.2f))
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        // El botón principal queda justo debajo del reloj, con reiniciar y saltar a los costados
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundBtn(G.RESET, { Pomodoro.reset(ctx) }, 44.dp, soft, Color.White)
            Box(
                Modifier.height(56.dp).width(190.dp).clip(RoundedCornerShape(28.dp))
                    .background(Color.White).clickable { Pomodoro.toggle(ctx) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            RoundBtn(G.NEXT, { Pomodoro.skip(ctx) }, 44.dp, soft, Color.White)
        }
    }
}

// ───────────────────────── Música ─────────────────────────

@Composable
fun TrackBlock(np: NowPlaying, progress: Float, onSubClick: () -> Unit) {
    val title = if (np.hasSession && np.title.isNotBlank()) np.title else "Nothing playing"
    val sub = when {
        !MediaRepo.hasAccess -> "Tap here for notification access"
        !np.hasSession -> "Open YouTube Music and play a track"
        else -> np.artist
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text(
            title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        Text(
            sub, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.clickable { onSubClick() }.padding(vertical = 2.dp),
        )
        Spacer(Modifier.height(8.dp))
        Bar(progress, Color.White, Modifier.fillMaxWidth(0.8f))
    }
}

@Composable
fun MusicControls(np: NowPlaying) {
    val on = np.hasSession
    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
        RoundBtn(G.PREV, { MediaRepo.prev() }, 44.dp, null, Color.White, on)
        RoundBtn(if (np.playing) G.PAUSE else G.PLAY, { MediaRepo.playPause() }, 56.dp, Color.White, Ink, on)
        RoundBtn(G.NEXT, { MediaRepo.next() }, 44.dp, null, Color.White, on)
    }
}

// ───────────────────────── Vinilo ─────────────────────────

private const val LABEL_K = 0.42f                 // radio de la etiqueta respecto del disco
private val ARM_PIVOT = Offset(0.905f, 0.10f)     // pivote del brazo, en fracciones del lado

@Composable
fun Vinyl(diameter: Dp, art: ImageBitmap?, base: Color, spinning: Boolean) {
    // La rotación se calcula cuadro a cuadro en vez de usar animateTo: así el disco sigue
    // girando aunque el teléfono tenga las animaciones del sistema desactivadas.
    val angle = remember { mutableStateOf(0f) }
    val speed = remember { floatArrayOf(0f) } // grados por segundo
    LaunchedEffect(spinning) {
        val target = if (spinning) 30f else 0f // ~17 rpm (la mitad de un disco de 33 rpm)
        var last = withFrameNanos { it }
        while (spinning || speed[0] > 0f) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.1f)
            last = now
            speed[0] = if (speed[0] < target) {
                minOf(target, speed[0] + 130f * dt)
            } else {
                maxOf(target, speed[0] - 130f * dt)
            }
            angle.value = (angle.value + speed[0] * dt) % 360f
        }
    }
    val armAngle by animateFloatAsState(if (spinning) 0f else -22f, tween(700), label = "arm")

    Box(Modifier.size(diameter)) {
        // 1) sombra del disco sobre la mesa
        Canvas(Modifier.fillMaxSize()) { drawDiscShadow() }
        // 2) disco con surcos y etiqueta: es lo único que gira. Se guarda como textura
        //    (Offscreen) y la GPU solo la rota, así no se redibuja cada cuadro.
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                rotationZ = angle.value
                compositingStrategy = CompositingStrategy.Offscreen
            }
        ) {
            drawDisc(art, base)
        }
        // 3) brillos fijos, sombreado de la etiqueta, eje y base del brazo
        Canvas(Modifier.fillMaxSize()) { drawGloss() }
        // 4) brazo que baja y sube
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                rotationZ = armAngle
                transformOrigin = TransformOrigin(ARM_PIVOT.x, ARM_PIVOT.y)
            }
        ) {
            drawArm()
        }
    }
}

private fun DrawScope.discRadius(): Float = size.minDimension / 2f * 0.92f

private fun DrawScope.drawDiscShadow() {
    val r = discRadius()
    val off = Offset(r * 0.02f, r * 0.05f)
    // varias capas casi transparentes, cada una un poco más grande: borde difuso
    for (k in 0..5) {
        drawCircle(Color.Black.copy(alpha = 0.07f), r * (1f + 0.012f * k), center + off)
    }
}

private fun DrawScope.drawDisc(art: ImageBitmap?, base: Color) {
    val r = discRadius()
    val lr = r * LABEL_K

    // cuerpo: un poco más claro al centro y más oscuro hacia el borde
    drawCircle(
        brush = Brush.radialGradient(
            0f to lerp(base, Color.White, 0.08f),
            0.6f to base,
            1f to lerp(base, Color.Black, 0.40f),
            center = center,
            radius = r,
        ),
        radius = r,
        center = center,
    )

    // borde exterior biselado
    drawCircle(lerp(base, Color.White, 0.10f).copy(alpha = 0.55f), r * 0.978f, center, style = Stroke(r * 0.045f))
    drawCircle(Color.Black.copy(alpha = 0.55f), r * 0.953f, center, style = Stroke(r * 0.008f))

    // surcos finitos, con dos pausas entre temas
    var rad = r * 0.945f
    var i = 0
    while (rad > r * 0.50f) {
        val gap = (rad > r * 0.615f && rad < r * 0.645f) || (rad > r * 0.775f && rad < r * 0.805f)
        if (gap) {
            drawCircle(Color.White.copy(alpha = 0.05f), rad, center, style = Stroke(1.2f))
        } else {
            val n = abs((sin(i * 12.9898f) * 43758.5453f) % 1f)
            drawCircle(Color.Black.copy(alpha = 0.10f + 0.12f * n), rad, center, style = Stroke(1.3f))
            drawCircle(Color.White.copy(alpha = 0.035f), rad - 1.6f, center, style = Stroke(0.9f))
        }
        rad -= r * 0.0105f
        i++
    }

    // zona lisa entre los surcos y la etiqueta
    drawCircle(Color.Black.copy(alpha = 0.45f), r * 0.495f, center, style = Stroke(2f))
    drawCircle(Color.White.copy(alpha = 0.06f), r * 0.475f, center, style = Stroke(r * 0.01f))

    // etiqueta central, más grande, con una sombra fina alrededor
    drawCircle(Color.Black.copy(alpha = 0.35f), lr + 2f, center, style = Stroke(4f))
    if (art != null) {
        val path = Path().apply { addOval(Rect(center, lr)) }
        clipPath(path) {
            drawImage(
                art,
                dstOffset = IntOffset((center.x - lr).roundToInt(), (center.y - lr).roundToInt()),
                dstSize = IntSize((lr * 2).roundToInt(), (lr * 2).roundToInt()),
                filterQuality = FilterQuality.Medium,
            )
        }
    } else {
        drawCircle(Color(0xFFEDE6D6), lr, center)
        drawCircle(Color(0xFFC9B79C), lr * 0.93f, center, style = Stroke(2f))
        val tick = Color(0xFFB59A78)
        for (k in 0 until 60) {
            val a = k * (2.0 * PI / 60.0)
            val dir = Offset(cos(a).toFloat(), sin(a).toFloat())
            drawLine(tick, center + dir * (lr * 0.80f), center + dir * (lr * 0.87f), strokeWidth = 2f)
        }
        drawCircle(Color(0xFFC9B79C), lr * 0.55f, center, style = Stroke(2f))
        // un puntito para que se note el giro cuando no hay carátula
        drawCircle(Color(0xFFB5503B), lr * 0.10f, center + Offset(lr * 0.38f, 0f))
    }
    drawCircle(Color.Black.copy(alpha = 0.25f), lr, center, style = Stroke(2f))
}

private fun DrawScope.drawGloss() {
    val r = discRadius()
    val lr = r * LABEL_K
    val s = size.minDimension

    // brillo fijo en dos lóbulos: la luz no gira con el disco
    val inner = lr * 1.06f
    val outer = r * 0.96f
    drawCircle(
        brush = Brush.sweepGradient(
            0.00f to Color.Transparent,
            0.28f to Color.Transparent,
            0.32f to Color.White.copy(alpha = 0.04f),
            0.375f to Color.White.copy(alpha = 0.20f),
            0.43f to Color.White.copy(alpha = 0.04f),
            0.47f to Color.Transparent,
            0.78f to Color.Transparent,
            0.82f to Color.White.copy(alpha = 0.04f),
            0.875f to Color.White.copy(alpha = 0.20f),
            0.93f to Color.White.copy(alpha = 0.04f),
            0.97f to Color.Transparent,
            1.00f to Color.Transparent,
            center = center,
        ),
        radius = (inner + outer) / 2f,
        center = center,
        style = Stroke(outer - inner),
    )

    // sombreado de la etiqueta (luz desde arriba a la izquierda)
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color.White.copy(alpha = 0.10f),
            0.6f to Color.Transparent,
            1f to Color.Black.copy(alpha = 0.22f),
            center = Offset(center.x - lr * 0.35f, center.y - lr * 0.35f),
            radius = lr * 1.7f,
        ),
        radius = lr,
        center = center,
    )

    // eje central
    drawCircle(Color.Black.copy(alpha = 0.35f), r * 0.05f, center + Offset(0f, 2f))
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color(0xFFF2F2F5),
            1f to Color(0xFF9A9AA4),
            center = center,
            radius = r * 0.045f,
        ),
        radius = r * 0.045f,
        center = center,
    )
    drawCircle(Color(0xFF0C0C10), r * 0.018f, center)

    // base fija del brazo (la placa no se mueve)
    val tl = Offset(s * 0.82f, s * 0.02f)
    val sz = Size(s * 0.17f, s * 0.16f)
    val cr = CornerRadius(s * 0.04f)
    drawRoundRect(Color.Black.copy(alpha = 0.28f), tl + Offset(s * 0.008f, s * 0.014f), sz, cr)
    drawRoundRect(
        brush = Brush.linearGradient(
            listOf(Color(0xFFE9E9EE), Color(0xFFB4B4BE)),
            start = tl,
            end = tl + Offset(sz.width, sz.height),
        ),
        topLeft = tl,
        size = sz,
        cornerRadius = cr,
    )
    drawRoundRect(Color.White.copy(alpha = 0.55f), tl, sz, cr, style = Stroke(1.5f))
    val pv = Offset(s * ARM_PIVOT.x, s * ARM_PIVOT.y)
    drawCircle(Color.Black.copy(alpha = 0.30f), s * 0.052f, pv)
    drawCircle(Color(0xFF6E6E78), s * 0.046f, pv)
}

private fun DrawScope.drawArm() {
    val s = size.minDimension
    val p = Offset(s * ARM_PIVOT.x, s * ARM_PIVOT.y)
    val h = Offset(s * 0.785f, s * 0.63f)   // fin del tubo
    val e = Offset(s * 0.70f, s * 0.728f)   // punta, donde apoya la púa
    val tube = s * 0.02f
    val head = s * 0.05f

    // sombra del brazo sobre el disco
    translate(left = s * 0.018f, top = s * 0.03f) {
        drawLine(Color.Black.copy(alpha = 0.20f), p, h, strokeWidth = tube, cap = StrokeCap.Round)
        drawLine(Color.Black.copy(alpha = 0.20f), h, e, strokeWidth = head, cap = StrokeCap.Round)
    }

    // tubo metálico
    drawLine(brush = metal(p, h, tube, false), start = p, end = h, strokeWidth = tube, cap = StrokeCap.Round)
    // cabezal blanco, torcido hacia el disco
    drawLine(brush = metal(h, e, head, true), start = h, end = e, strokeWidth = head, cap = StrokeCap.Round)
    // cápsula oscura al final del cabezal
    drawLine(Color(0xFF2A2A30), h + (e - h) * 0.62f, e, strokeWidth = head * 0.62f, cap = StrokeCap.Round)

    // tapa del pivote
    drawCircle(
        brush = Brush.radialGradient(
            0f to Color(0xFFFAFAFC),
            1f to Color(0xFF9C9CA6),
            center = p - Offset(s * 0.01f, s * 0.01f),
            radius = s * 0.04f,
        ),
        radius = s * 0.032f,
        center = p,
    )
}

private fun unit(v: Offset): Offset {
    val l = sqrt(v.x * v.x + v.y * v.y)
    return Offset(v.x / l, v.y / l)
}

/** Degradé a lo ancho del tubo para que parezca un cilindro. */
private fun metal(a: Offset, b: Offset, w: Float, white: Boolean): Brush {
    val u = unit(b - a)
    val n = Offset(-u.y, u.x) * (w / 2f)
    val m = (a + b) * 0.5f
    val colors = if (white) {
        listOf(Color(0xFFC9C9D1), Color(0xFFFFFFFF), Color(0xFFD3D3DA))
    } else {
        listOf(Color(0xFF8A8A94), Color(0xFFF6F6F8), Color(0xFFA6A6B0))
    }
    return Brush.linearGradient(colors, start = m - n, end = m + n)
}

// ───────────────────────── Ajustes ─────────────────────────

@Composable
fun SettingsPanel(onClose: () -> Unit) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxSize().background(Color(0xF2101014)).systemBarsPadding()
            .verticalScroll(rememberScrollState()).padding(20.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Settings", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            RoundBtn(G.CLOSE, onClose, 44.dp, null, Color.White)
        }
        Spacer(Modifier.height(8.dp))

        StepRow(
            label = "Focus mode",
            value = "${Prefs.focusMin} min",
            onMinus = {
                val next = (Prefs.focusMin - 5).coerceAtLeast(5)
                Prefs.setFocus(next)
                Pomodoro.refreshIdle()
            },
            onPlus = {
                val next = if (Prefs.focusMin < 5) 5 else Prefs.focusMin + 5
                Prefs.setFocus(next)
                Pomodoro.refreshIdle()
            }
        )
        StepRow(
            label = "Short break",
            value = "${Prefs.shortMin} min",
            onMinus = {
                val next = (Prefs.shortMin - 1).coerceAtLeast(1)
                Prefs.setShort(next)
                Pomodoro.refreshIdle()
            },
            onPlus = {
                Prefs.setShort(Prefs.shortMin + 1)
                Pomodoro.refreshIdle()
            }
        )
        StepRow(
            label = "Long break",
            value = "${Prefs.longMin} min",
            onMinus = {
                val next = (Prefs.longMin - 5).coerceAtLeast(10)
                Prefs.setLong(next)
                Pomodoro.refreshIdle()
            },
            onPlus = {
                val next = if (Prefs.longMin < 10) 10 else Prefs.longMin + 5
                Prefs.setLong(next)
                Pomodoro.refreshIdle()
            }
        )
        StepRow("Focuses until long break", "${Prefs.cycles}",
            { Prefs.updateCycles(Prefs.cycles - 1) },
            { Prefs.updateCycles(Prefs.cycles + 1) })
        StepRow(
            "Dim screen after",
            if (Prefs.dimAfterSec == 0) "Nunca" else "${Prefs.dimAfterSec / 60} min",
            { Prefs.updateDimAfter(Prefs.dimAfterSec - 60) },
            { Prefs.updateDimAfter(Prefs.dimAfterSec + 60) },
        )

        Spacer(Modifier.height(14.dp))
        Text("Vinyl color", color = Color.White, fontSize = 15.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            for (i in listOf(0, 4)) {
                val col = if (i == 4) Color(0xFF6D5C8A) else vinylColor(i, null)
                val ring = if (Prefs.vinylStyle == i) {
                    Modifier.border(3.dp, Color.White, CircleShape)
                } else {
                    Modifier.border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                }
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(col).then(ring)
                        .clickable { Prefs.setVinyl(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (i == 4) Text("C", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("C matches the cover color", color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)

        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Keep screen on", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Pill(if (Prefs.keepScreenOn) "Yes" else "No") { Prefs.setKeepScreen(!Prefs.keepScreenOn) }
        }

        Spacer(Modifier.height(20.dp))
        Text("If the vinyl stops responding:", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("Notification access") { openSystem(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Pill("App launch (Huawei)") { openHuaweiStartup(ctx) }
        }
    }
}

private fun openHuaweiStartup(ctx: Context) {
    try {
        ctx.startActivity(
            Intent().setComponent(
                ComponentName(
                    "com.huawei.systemmanager",
                    "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                )
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (_: Exception) {
        openSystem(ctx, Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    }
}

@Composable
fun StepRow(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        StepChip("−", onMinus)
        Text(
            value, color = Color.White, fontSize = 15.sp, textAlign = TextAlign.Center,
            modifier = Modifier.width(64.dp),
        )
        StepChip("+", onPlus)
    }
}

@Composable
fun StepChip(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 20.sp)
    }
}

@Composable
fun Pill(text: String, onClick: () -> Unit) {
    Box(
        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.12f)).clickable { onClick() }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontSize = 14.sp)
    }
}

// ───────────────────────── Piezas comunes ─────────────────────────

@Composable
fun Bar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.height(3.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.15f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f)).background(color))
    }
}

@Composable
fun RoundBtn(
    g: G,
    onClick: () -> Unit,
    diameter: Dp,
    fill: Color?,
    tint: Color,
    enabled: Boolean = true,
) {
    val bg = if (fill != null) Modifier.background(fill) else Modifier
    Box(
        Modifier.size(diameter).alpha(if (enabled) 1f else 0.35f).clip(CircleShape).then(bg)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Glyph(g, tint, Modifier.size(diameter * 0.5f))
    }
}

enum class G { PLAY, PAUSE, NEXT, PREV, RESET, SETTINGS, CLOSE }

/** Íconos dibujados a mano para no depender de librerías extra. */
@Composable
fun Glyph(g: G, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height

        fun tri(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
            val p = Path()
            p.moveTo(x1 * w, y1 * h)
            p.lineTo(x2 * w, y2 * h)
            p.lineTo(x3 * w, y3 * h)
            p.close()
            drawPath(p, color)
        }

        fun bar(x: Float, wd: Float) {
            drawRoundRect(color, Offset(x * w, 0.2f * h), Size(wd * w, 0.6f * h), CornerRadius(0.03f * w))
        }

        when (g) {
            G.PLAY -> tri(0.28f, 0.14f, 0.86f, 0.5f, 0.28f, 0.86f)
            G.PAUSE -> {
                bar(0.24f, 0.18f)
                bar(0.58f, 0.18f)
            }
            G.NEXT -> {
                tri(0.16f, 0.2f, 0.68f, 0.5f, 0.16f, 0.8f)
                bar(0.72f, 0.12f)
            }
            G.PREV -> {
                tri(0.84f, 0.2f, 0.32f, 0.5f, 0.84f, 0.8f)
                bar(0.16f, 0.12f)
            }
            G.RESET -> {
                val cx = w / 2f
                val cy = h / 2f
                val r = w * 0.32f
                drawArc(
                    color = color,
                    startAngle = -40f,
                    sweepAngle = 300f,
                    useCenter = false,
                    topLeft = Offset(cx - r, cy - r),
                    size = Size(r * 2, r * 2),
                    style = Stroke(width = w * 0.09f, cap = StrokeCap.Round),
                )
                // punta de flecha al final del arco (260°)
                val a = Math.toRadians(260.0)
                val px = cx + r * cos(a).toFloat()
                val py = cy + r * sin(a).toFloat()
                val tx = -sin(a).toFloat()
                val ty = cos(a).toFloat()
                val nx = cos(a).toFloat()
                val ny = sin(a).toFloat()
                val k = w * 0.16f
                val p = Path()
                p.moveTo(px + tx * k, py + ty * k)
                p.lineTo(px + nx * k * 0.8f, py + ny * k * 0.8f)
                p.lineTo(px - nx * k * 0.8f, py - ny * k * 0.8f)
                p.close()
                drawPath(p, color)
            }
            G.SETTINGS -> {
                val ys = listOf(0.28f, 0.5f, 0.72f)
                val ks = listOf(0.34f, 0.66f, 0.45f)
                for (i in 0..2) {
                    drawLine(
                        color, Offset(0.16f * w, ys[i] * h), Offset(0.84f * w, ys[i] * h),
                        strokeWidth = 0.07f * w, cap = StrokeCap.Round,
                    )
                    drawCircle(color, 0.10f * w, Offset(ks[i] * w, ys[i] * h))
                }
            }
            G.CLOSE -> {
                drawLine(color, Offset(0.25f * w, 0.25f * h), Offset(0.75f * w, 0.75f * h), strokeWidth = 0.08f * w, cap = StrokeCap.Round)
                drawLine(color, Offset(0.75f * w, 0.25f * h), Offset(0.25f * w, 0.75f * h), strokeWidth = 0.08f * w, cap = StrokeCap.Round)
            }
        }
    }
}

// ───────────────────────── Clock ─────────────────────────
@Composable
fun ClockLabel(modifier: Modifier = Modifier) {
    val fmt = remember { java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm") }
    var text by remember { mutableStateOf(java.time.LocalDateTime.now().format(fmt)) }
    LaunchedEffect(Unit) {
        while (true) {
            text = java.time.LocalDateTime.now().format(fmt)
            // espera justo hasta el próximo minuto, así no gasta batería
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50L)
        }
    }
    Text(
        text,
        color = Color.White.copy(alpha = 0.40f),
        fontSize = 16.sp,
        fontWeight = FontWeight.Light,
        modifier = modifier,
    )
}