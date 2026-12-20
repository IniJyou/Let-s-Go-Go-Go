package app.letsgogogo

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class SignatureColors(val ink: Color, light: Color, deep: Color) {
    RUN(Color(0xffff5722), Color(0xffffaf46), Color(0xffff363e)),
    WALK(Color(0xff34c759), Color(0xff96e84a), Color(0xff02ab83)),
    CYCLE(Color(0xff3478f6), Color(0xff56d8ff), Color(0xff4655f6)),
    BADMINTON(Color(0xffff9f0a), Color(0xffffdc57), Color(0xffff7319)),
    STRETCH(Color(0xffaf52de), Color(0xffe699ff), Color(0xff8053eb));

    val outer = Brush.linearGradient(listOf(light, ink, deep), Offset(75f, 17f), Offset(185f, 224f))
    val inner = Brush.linearGradient(listOf(deep, ink, light), Offset(175f, 33f), Offset(88f, 223f))
    val bars = Brush.linearGradient(listOf(light, ink, deep), Offset(24f, 12f), Offset(221f, 230f))
}

private val Sport.signatureColors get() = when (this) {
    Sport.RUN -> SignatureColors.RUN
    Sport.WALK -> SignatureColors.WALK
    Sport.CYCLE -> SignatureColors.CYCLE
    Sport.BADMINTON -> SignatureColors.BADMINTON
    Sport.STRETCH -> SignatureColors.STRETCH
}
internal val Sport.signatureInk get() = signatureColors.ink
internal enum class SignatureLayer { TIME, RATIO, SPEED }

// One 256-unit coordinate system for rendering and hit testing at all three sizes.
private class RingLayout(signature: WorkoutSignature) {
    private val count = signature.rings.size
    private val bars = signature.speedCount > 0
    private val ratio = signature.ratio != null
    val width = if (bars) floatArrayOf(17f, 12f, 9f)[count - 1] else floatArrayOf(24f, 18f, 14f)[count - 1]
    val spacing = width + if (bars) 5f else 8f
    val outer = (if (bars) 86f else 123f) - width / 2
    val inner = outer - spacing * (count - 1) - width / 2 - if (bars) 13f else 19f
    val thin = if (bars) (if (count == 1) 12f else 9f) else (if (count == 1) 17f else 13f)
    val stamp = inner - thin / 2 - if (bars) 8f else 10f

    fun hit(radius: Float) = when {
        radius > 128 -> null
        bars && radius >= 89 -> SignatureLayer.SPEED
        radius > inner + thin / 2 + 4 -> SignatureLayer.TIME
        ratio && radius >= stamp -> SignatureLayer.RATIO
        else -> null
    }
}

private val directions = List(SPEED_BINS) { i ->
    val angle = 2 * PI * i / SPEED_BINS
    Offset(sin(angle).toFloat(), -cos(angle).toFloat())
}

private fun Float.progress(start: Int, length: Int) = ((this - start) / length).coerceIn(0f, 1f)

@Composable
internal fun SignatureGraphic(
    sport: Sport, signature: WorkoutSignature, diameter: Dp, animate: Boolean = false,
    selected: SignatureLayer? = null, select: ((SignatureLayer) -> Unit)? = null
) {
    val colors = sport.signatureColors
    val layout = remember(signature) { RingLayout(signature) }
    val mini = diameter < 60.dp
    val reveal = if (animate && ValueAnimator.areAnimatorsEnabled()) remember { Animatable(0f) } else null
    if (reveal != null) LaunchedEffect(reveal) { reveal.animateTo(1100f, tween(1100, easing = LinearEasing)) }
    val touch = if (select == null) Modifier else Modifier.pointerInput(layout, select) {
        detectTapGestures { point ->
            val radius = (point - Offset(size.width / 2f, size.height / 2f)).getDistance() * 256 / size.width
            layout.hit(radius)?.let(select)
        }
    }
    val bounce = if (reveal == null) Modifier else Modifier.graphicsLayer {
        val grow = sin(PI * reveal.value.progress(900, 200)).toFloat() * .032f
        scaleX = 1 + grow
        scaleY = 1 + grow
    }
    Box(Modifier.size(diameter).then(touch).then(bounce), contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val elapsed = reveal?.value ?: 1100f
            fun opacity(layer: SignatureLayer) = if (selected == null || selected == layer) 1f else .15f
            scale(size.minDimension / 256f, pivot = Offset.Zero) {
                signature.rings.forEachIndexed { i, fraction ->
                    drawSignatureRing(layout.outer - i * layout.spacing, layout.width, fraction, colors.outer,
                        elapsed.progress(150, 400), opacity(SignatureLayer.TIME), mini)
                }
                signature.ratio?.let { fraction ->
                    drawSignatureRing(layout.inner, layout.thin, fraction, colors.inner,
                        elapsed.progress(300, 400), opacity(SignatureLayer.RATIO), mini)
                }
                signature.relative.forEachIndexed { i, speed ->
                    if (speed == null) return@forEachIndexed
                    val progress = elapsed.progress(450 + i * 12, 160)
                    if (progress == 0f) return@forEachIndexed
                    val start = Offset(128f, 128f) + directions[i] * 94f
                    val end = start + directions[i] * ((5 + 22 * speed) * progress)
                    drawLine(colors.bars, start, end, if (mini) 11f else 9.5f, cap = StrokeCap.Round,
                        alpha = (.57f + .43f * speed) * opacity(SignatureLayer.SPEED) * progress)
                }
            }
        }
        val radius = diameter * (layout.stamp / 256f)
        val fade = if (reveal == null) Modifier else Modifier.graphicsLayer { alpha = reveal.value.progress(0, 150) }
        Column(Modifier.size(radius * 2).then(fade).background(colors.ink.copy(.11f), CircleShape),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            val glyph = when {
                signature.compact -> .91f
                mini -> 1.55f
                else -> 1.26f
            }
            LineIcon(sport.symbol(), colors.ink, Modifier.size(radius * glyph))
            if (signature.compact) {
                val label = with(LocalDensity.current) { (radius * .45f).toSp() }
                Text(appText(R.string.signature_turns, signature.completeTurns), color = Ink,
                    fontSize = label, lineHeight = label, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

private fun DrawScope.drawSignatureRing(
    radius: Float, width: Float, fraction: Float, paint: Brush, progress: Float, alpha: Float, mini: Boolean
) {
    val start = Offset(128 - radius, 128 - radius)
    val size = Size(radius * 2, radius * 2)
    drawCircle(Subtle, radius, Offset(128f, 128f), alpha = alpha, style = Stroke(width))
    if (fraction <= 0 || progress == 0f) return
    val sweep = 360 * fraction * progress
    val strength = alpha * (progress * 5).coerceAtMost(1f)
    drawArc(paint, -90f, sweep, false, start, size, alpha = strength, style = Stroke(width, cap = StrokeCap.Round))
    if (!mini) drawArc(Color.White, -90f, sweep, false, start - Offset(0f, width * .21f), size,
        alpha = strength * .24f, style = Stroke(width * .18f, cap = StrokeCap.Round))
}
