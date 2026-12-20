package app.letsgogogo

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import kotlin.math.*

private const val HOLD = 520L
private const val GAP = 820L
private val blueLight = Color(0xff36a6ff)
private val teal = Color(0xff38998d)
private enum class Ending { BRAND, SECRET }

// The brand-only source set provides no media player.
internal interface EggPlayback {
    val failed: Boolean
    val finished: Boolean
    fun playhead(): Int
    fun close()
    @Composable fun Frame(timer: Float, offset: Offset)
}

internal fun Float.phase(start: Int, end: Int) = ((this - start) / (end - start)).coerceIn(0f, 1f)
private fun smooth(x: Float) = x * x * (3f - 2f * x)

@Composable
internal fun AboutEgg(content: @Composable (@Composable () -> Unit) -> Unit) {
    var taps by remember { mutableIntStateOf(0) }
    var pressedAt by remember { mutableLongStateOf(0L) }
    var ending by remember { mutableStateOf<Ending?>(null) }
    var movie by remember { mutableStateOf<EggPlayback?>(null) }
    var position by remember { mutableStateOf(Offset.Zero) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    var ms by remember { mutableFloatStateOf(0f) }
    val haptic = LocalHapticFeedback.current
    val newMovie: (() -> EggPlayback)? = EggResources.create

    fun clear() {
        movie?.close()
        movie = null
        ending = null
        ms = 0f
        taps = 0
        pressedAt = 0L
    }
    fun startEnding(held: Boolean) {
        clear()
        if (held && newMovie != null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            movie = newMovie()
            ending = Ending.SECRET
        } else ending = Ending.BRAND
    }
    fun tap(held: Boolean) {
        if (taps == 2) startEnding(held)
        else if (held) clear() else taps++
    }

    LifecycleResumeEffect(Unit) { onPauseOrDispose { clear() } }
    BackHandler(enabled = ending != null) { clear() }
    LaunchedEffect(taps, pressedAt) {
        if (pressedAt == 0L && taps > 0) {
            delay(GAP)
            taps = 0
        } else if (pressedAt != 0L && taps == 2) {
            delay((HOLD - (SystemClock.uptimeMillis() - pressedAt)).coerceAtLeast(0))
            if (pressedAt != 0L && ending == null) startEnding(true)
        }
    }
    LaunchedEffect(ending) {
        val mode = ending ?: return@LaunchedEffect
        val player = movie
        val start = withFrameMillis { it }
        var retract = 0L
        while (ending == mode) {
            val now = withFrameMillis { it }
            val elapsed = now - start
            if (player == null) {
                ms = elapsed.toFloat()
                if (elapsed >= 2530) break
            } else {
                if (player.failed || elapsed > 8300L) {
                    startEnding(false)
                    return@LaunchedEffect
                }
                ms = when {
                    elapsed < 1800 -> elapsed.toFloat()
                    player.finished -> {
                        if (retract == 0L) retract = now
                        5450f + (now - retract)
                    }
                    else -> 1800f + player.playhead()
                }
                if (ms >= 5800) break
            }
        }
        if (ending == mode) clear()
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        val hidden = ending == Ending.SECRET
        val blur = 10f * ms.phase(0, 450) * (1f - ms.phase(5450, 5800))
        val shell = if (ending == null) Modifier else Modifier.clearAndSetSemantics { }
        Box(shell.then(if (hidden && blur > .01f) Modifier.blur(blur.dp) else Modifier)) {
            content {
                val icon = Modifier.size(84.dp).onGloballyPositioned {
                    position = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
                }.pointerInput(Unit) {
                    detectTapGestures(onPress = {
                        if (ending == null) {
                            val down = SystemClock.uptimeMillis()
                            pressedAt = down
                            val up = tryAwaitRelease()
                            // The long-press timer clears this token before the finger lifts.
                            if (down == pressedAt) {
                                pressedAt = 0L
                                if (up) tap(SystemClock.uptimeMillis() - down >= HOLD) else clear()
                            }
                        }
                    })
                }.semantics {
                    role = Role.Button
                    contentDescription = appText(R.string.app_name)
                    onClick { tap(false); true }
                }
                EggButton(icon, taps, pressedAt != 0L, newMovie != null, ending != null)
            }
        }
        val mode = ending
        if (mode != null) {
            val offset = position - origin
            if (hidden) {
                val timer = ms
                if (timer < 700) Gather(timer, offset)
                movie?.Frame(timer, offset)
                if (timer >= 5450) {
                    MovingMark(offset, 1f - smooth(timer.phase(5450, 5800)), timer.phase(5600, 5740))
                }
            } else Brand(ms, offset)

            // This new hit target can receive a new gesture only, never the initiating pointer-up.
            Box(Modifier.matchParentSize().pointerInput(mode) {
                detectTapGestures { clear() }
            }.semantics {
                role = Role.Button
                onClick(appText(R.string.egg_skip)) { clear(); true }
            })
        }
    }
}

@Composable
private fun EggButton(modifier: Modifier, taps: Int, down: Boolean, secret: Boolean, playing: Boolean) {
    val beat = remember { Animatable(1f) }
    val charge = remember { Animatable(0f) }
    LaunchedEffect(taps) {
        if (taps > 0) {
            beat.snapTo(0f)
            beat.animateTo(1f, tween(GAP.toInt(), easing = LinearEasing))
        } else beat.snapTo(1f)
    }
    LaunchedEffect(down) {
        if (taps == 2 && down && secret) charge.animateTo(1f, tween(HOLD.toInt(), easing = LinearEasing))
        else charge.snapTo(0f)
    }
    Box(modifier.graphicsLayer { alpha = if (playing) 0f else 1f }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            if (taps == 2) repeat(2) { i ->
                val p = ((beat.value - i * .11f) * 1.6f).coerceIn(0f, 1f)
                drawCircle((if (i == 0) Coral else teal).copy((1f - p) * .72f),
                    size.width * (.51f + .42f * p), style = Stroke(1.7.dp.toPx()))
            }
            if (charge.value > 0f) {
                val r = size.width * (.63f + .35f * charge.value)
                drawCircle(Brush.radialGradient(listOf(blueLight, blueLight.copy(.66f), Color.Transparent),
                    radius = r), r, alpha = charge.value)
            }
        }
        Box(Modifier.graphicsLayer {
            val pop = sin(PI * (beat.value * 2.35f).coerceAtMost(1f)).toFloat()
            translationY = -8.dp.toPx() * pop
            scaleX = if (down) .94f else 1f + .055f * pop
            scaleY = scaleX
            rotationZ = -3f * pop
        }) { AppMark(84.dp) }
        if (taps > 0) Text(if (taps == 1) "Go" else "Go Go",
            Modifier.offset(x = 80.dp).graphicsLayer {
                alpha = (1f - beat.value).times(4).coerceAtMost(1f)
                translationY = -beat.value * 10.dp.toPx()
            }, fontWeight = FontWeight.Black, fontSize = 16.sp, fontStyle = FontStyle.Italic,
            color = if (taps == 1) DeepCoral else teal)
    }
}

@Composable
private fun MovingMark(from: Offset, lift: Float, opacity: Float = 1f, brand: Boolean = false) {
    Box(Modifier.fillMaxSize().graphicsLayer {
        translationX = (from.x - size.width / 2) * (1 - lift)
        translationY = (from.y - size.height / 2) * (1 - lift) - if (brand) size.height * .08f * lift else 0f
        alpha = opacity
    }, contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer {
            scaleX = 1f + lift * (if (brand) .53f else .08f)
            scaleY = scaleX
            rotationZ = sin(PI * lift).toFloat() * 8f
        }) { AppMark(84.dp) }
    }
}

@Composable
private fun Brand(t: Float, from: Offset) {
    val lift = smooth(t.phase(0, 480)) * (1f - smooth(t.phase(2110, 2530)))
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = t.phase(0, 220) * (1f - t.phase(2110, 2530)) }
        .background(Brush.radialGradient(listOf(CardSurface, if (darkUi) CanvasGray else Color(0xffe7f2ef))))) {
        Canvas(Modifier.matchParentSize()) {
            repeat(6) { i ->
                val p = t.phase(140 + i * 145, 1710 + i * 145)
                drawCircle((if (i % 2 == 0) Coral else teal).copy(.48f * sin(PI * p).toFloat().coerceAtLeast(0f)),
                    size.width * (.16f + .6f * p), Offset(center.x, size.height * .42f), style = Stroke(1.5.dp.toPx()))
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = maxHeight * .55f), horizontalAlignment = Alignment.CenterHorizontally) {
            Row {
                listOf("Let’s ", "Go ", "Go ", "Go!").forEachIndexed { i, word ->
                    val p = t.phase(320 + i * 114, 635 + i * 114)
                    Text(word, Modifier.graphicsLayer { alpha = p; translationY = (1 - p) * 22.dp.toPx() },
                        fontWeight = FontWeight.ExtraBold, fontSize = 31.sp,
                        color = listOf(Ink, DeepCoral, teal, Ink)[i])
                }
            }
            val p = t.phase(830, 1230)
            Text(appText(R.string.egg_tagline), Modifier.padding(top = 10.dp).graphicsLayer {
                alpha = p
                translationY = (1 - p) * 12.dp.toPx()
            }, color = Muted, fontWeight = FontWeight.Medium)
        }
    }
    MovingMark(from, lift, brand = true)
}

@Composable
private fun Gather(t: Float, from: Offset) {
    val progress = smooth(t.phase(0, 600))
    Canvas(Modifier.fillMaxSize()) {
        drawRect(Color(0xff041327), alpha = progress * .94f)
        val focus = from + (center - from) * progress
        val tint = lerp(Coral, blueLight, t.phase(0, 330))
        val glow = size.width * (.38f + progress * .35f)
        drawCircle(Brush.radialGradient(listOf(tint, tint.copy(.28f), Color.Transparent), focus, glow),
            glow, focus, alpha = progress)
        repeat(3) { i ->
            val r = (52 + 12 * i).dp.toPx()
            drawCircle(tint.copy(progress), r, focus, style = Stroke((3 - i * .7f).dp.toPx()))
        }
        repeat(42) { i ->
            val a = i * 2.4f + progress * .67f
            val distance = size.width * (.36f + .12f * (i % 5)) * (1f - progress)
            val unit = Offset(cos(a), sin(a))
            drawLine(Color(0xffabfaff).copy(progress), focus + unit * distance,
                focus + unit * (distance + 9.dp.toPx()), (1 + i % 3).dp.toPx(), StrokeCap.Round)
        }
        drawCircle(Color.White, size.maxDimension * t.phase(490, 645), center)
    }
    MovingMark(from, progress, 1f - t.phase(460, 590))
}
