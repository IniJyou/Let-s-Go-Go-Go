package app.letsgogogo

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

internal val PageEase = CubicBezierEasing(.32f, .72f, 0f, 1f)
internal val SettleEase = CubicBezierEasing(.22f, 1f, .36f, 1f)

internal const val TabMillis = 320
internal val TabEase = CubicBezierEasing(.22f, .80f, .25f, 1f)

private val Screen.tabIndex get() = when (this) {
    Screen.Today -> 0
    Screen.Home, is Screen.Prepare -> 1
    Screen.History -> 2
    else -> -1
}

private fun Screen.parent(): Screen? = when (this) {
    is Screen.Category, Screen.Settings -> Screen.History
    Screen.About, Screen.Permissions -> Screen.Settings
    is Screen.Records -> origin
    is Screen.Editor -> origin
    is Screen.Detail -> origin
    is Screen.Entry -> origin
    is Screen.Quick -> origin
    Screen.Plan -> Screen.Today
    Screen.AdjustPlans -> Screen.Plan
    else -> null
}

private fun AnimatedContentTransitionScope<Screen>.pageMotion(): ContentTransform {
    val from = initialState
    val to = targetState
    val shift = to.tabIndex - from.tabIndex
    // A live session has its own clock, map and controls. Never retain it for an exit transition.
    if (from is Screen.Live || to is Screen.Live) return EnterTransition.None togetherWith ExitTransition.None
    if (from.tabIndex >= 0 && to.tabIndex >= 0 && shift != 0) {
        val direction = if (shift < 0) -1 else 1
        val slide = tween<androidx.compose.ui.unit.IntOffset>(TabMillis, easing = TabEase)
        val enter = slideInHorizontally(slide) { direction * it / 4 } +
            fadeIn(tween(190, easing = TabEase))
        val exit = slideOutHorizontally(slide) { -direction * it / 7 } +
            fadeOut(tween(165)) + scaleOut(tween(220, easing = TabEase), targetScale = .975f)
        return enter togetherWith exit
    }
    val form = from is Screen.Editor
    val back = form || from.parent() == to || (to.tabIndex >= 0 && from.tabIndex < 0)
    if (form || to is Screen.Editor) {
        val rise = slideInVertically(tween(340, easing = PageEase)) { it / 4 } + fadeIn(tween(160))
        val fall = slideOutVertically(tween(260, easing = PageEase)) { it / 4 } + fadeOut(tween(170))
        return if (back) (fadeIn(tween(170)) togetherWith fall).apply { targetContentZIndex = -1f }
        else rise togetherWith fadeOut(tween(190))
    }
    val slide = tween<androidx.compose.ui.unit.IntOffset>(360, easing = PageEase)
    return if (back) {
        (slideInHorizontally(slide) { -it / 5 } togetherWith slideOutHorizontally(slide) { it })
            .apply { targetContentZIndex = -1f }
    } else {
        slideInHorizontally(slide) { it } togetherWith slideOutHorizontally(slide) { -it / 5 }
    }
}

@Composable
internal fun PageTransition(page: Screen, content: @Composable (Screen) -> Unit) {
    AnimatedContent(page, modifier = Modifier.fillMaxSize(), label = "页面切换",
        transitionSpec = { pageMotion().using(null) }) { visible ->
        // The old page remains visible during a push, but its controls must no longer accept input.
        val guard = if (visible == page) Modifier else Modifier.clearAndSetSemantics { }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        Box(Modifier.fillMaxSize().background(CanvasGray).then(guard)) { content(visible) }
    }
}

// Draw-time scaling keeps measurement, hit targets and scroll cancellation unchanged.
internal data class PressScale(val factor: Float) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressNode(interactionSource, factor)
}

private class PressNode(private val source: InteractionSource, private val factor: Float) :
    Modifier.Node(), DrawModifierNode {
    private val amount = Animatable(1f)

    override fun onAttach() {
        coroutineScope.launch {
            amount.snapTo(1f)
            source.interactions.collectLatest { event ->
                when (event) {
                    is PressInteraction.Press -> amount.animateTo(factor, tween(95, easing = PageEase))
                    is PressInteraction.Release -> {
                        // A tap inside a scroll container can emit press and release in the same frame.
                        if (amount.value > (1f + factor) / 2) amount.animateTo(factor, tween(60, easing = PageEase))
                        amount.animateTo(1f, tween(160, easing = PageEase))
                    }
                    else -> amount.animateTo(1f, tween(110))
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        scale(amount.value) { this@draw.drawContent() }
    }
}

internal fun Modifier.pressClick(
    factor: Float = .98f, label: String? = null, onClick: () -> Unit
) = clickable(interactionSource = null, indication = PressScale(factor), role = Role.Button,
    onClickLabel = label, onClick = onClick)

internal fun Modifier.pressSelect(selected: Boolean, role: Role, onClick: () -> Unit) =
    selectable(selected, interactionSource = null, indication = PressScale(.95f), role = role, onClick = onClick)

@Composable
internal fun ElapsedDigits(value: String, size: Int) {
    // Roll only changed digits. A screen reader gets one complete, current timestamp.
    Row(Modifier.clearAndSetSemantics { text = AnnotatedString(value) }) {
        key(value.length) {
            value.forEach { digit ->
                if (digit == ':') Digits(":", size)
                else AnimatedContent(digit, modifier = Modifier.clipToBounds(), label = "计时数字",
                    transitionSpec = {
                        val slide = tween<androidx.compose.ui.unit.IntOffset>(180, easing = PageEase)
                        (slideInVertically(slide) { it } togetherWith slideOutVertically(slide) { -it }).using(null)
                    }) { Digits(it.toString(), size) }
            }
        }
    }
}

// Keep the currently measured value in the text and accessibility tree at all times.
@Composable
internal fun Modifier.updatedNumber(value: String): Modifier {
    var previous by rememberSaveable { mutableStateOf(value) }
    val pulse = remember { Animatable(0f) }
    var entering by remember { mutableStateOf(true) }
    LaunchedEffect(value) {
        val wait = if (entering) 160 else 0
        entering = false
        if (previous == value) return@LaunchedEffect
        previous = value
        pulse.animateTo(1f, tween(115, delayMillis = wait, easing = PageEase))
        pulse.animateTo(0f, tween(250, easing = SettleEase))
    }
    return graphicsLayer {
        translationY = -2.dp.toPx() * pulse.value
        scaleX = 1f + .075f * pulse.value
        scaleY = scaleX
    }
}

// Restore the previous fill on return from an editor, without replaying from zero on every tab visit.
@Composable
internal fun rememberedFill(value: Float, durationMillis: Int): State<Float> {
    val target = value.coerceIn(0f, 1f)
    var last by rememberSaveable { mutableFloatStateOf(target) }
    val fill = remember { Animatable(last) }
    var entering by remember { mutableStateOf(true) }
    LaunchedEffect(target) {
        val wait = if (entering) 140 else 0
        entering = false
        last = target
        if (fill.value != target) fill.animateTo(target,
            tween(durationMillis, delayMillis = wait, easing = SettleEase))
    }
    return fill.asState()
}
