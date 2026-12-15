package com.example.braindump.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.braindump.ui.motion.BdBlurSupported
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.BdOverlayMath
import com.example.braindump.ui.motion.BdOverlaySpecs
import com.example.braindump.ui.motion.LocalBdOverlay
import com.example.braindump.ui.motion.LocalBdReduceMotion
import com.example.braindump.ui.motion.TactileSpecs
import com.example.braindump.ui.theme.BrainDumpTheme
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.LocalFocusManager

internal class OverlayGate {
    var closing by mutableStateOf(false)
        private set

    fun beginClose(): Boolean {
        if (closing) return false
        closing = true
        return true
    }

    fun perform(action: () -> Unit) {
        if (!closing) action()
    }
}

private val LocalGate = staticCompositionLocalOf<OverlayGate?> { null }

internal fun shouldDismissSheet(drag: Float, height: Int, cancelled: Boolean) =
    !cancelled && height > 0 && drag > height * 0.25f

private enum class OverlayPlacement { Center, Bottom }

/** Swallows taps so a tap on a panel never reaches the scrim behind it (which would dismiss it). */
private fun Modifier.consumeTaps(): Modifier = this.pointerInput(Unit) { detectTapGestures { } }

/**
 * The one overlay window behind every dialog and sheet.
 *
 * A single progress value (0 to 1) drives everything together: the scrim fade, the panel's
 * scale/rise (or slide), and the blur of the screen behind (published to [LocalBdOverlay], which the
 * app root turns into one RenderEffect). Opening is a spring, closing is a short ease-out; confirm,
 * cancel, outside taps and Android Back all go through the same [close] so the exit always plays.
 * It is a real dialog window, so Back, focus and the keyboard behave normally.
 */
@Composable
private fun BdOverlayWindow(
    onDismiss: () -> Unit,
    placement: OverlayPlacement,
    panel: @Composable BoxScope.(progress: Animatable<Float, AnimationVector1D>, close: () -> Unit) -> Unit
) {
    val overlay = LocalBdOverlay.current
    val reduce = LocalBdReduceMotion.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    val key = remember { Any() }
    val gate = remember { OverlayGate() }
    val strength = if (placement == OverlayPlacement.Bottom) BdOverlaySpecs.SHEET_BLUR_FRACTION else 1f

    LaunchedEffect(Unit) {
        if (!reduce) {
            progress.animateTo(
                1f,
                if (placement == OverlayPlacement.Center) BdOverlaySpecs.dialogOpen else BdOverlaySpecs.sheetOpen
            )
        }
    }
    LaunchedEffect(overlay, key) {
        snapshotFlow { progress.value.coerceIn(0f, 1f) }.collect { overlay.setLevel(key, it * strength) }
    }
    DisposableEffect(overlay, key) { onDispose { overlay.remove(key) } }

    val close: () -> Unit = {
        if (gate.beginClose()) {
            scope.launch {
                if (reduce) progress.snapTo(0f)
                else progress.animateTo(
                    0f,
                    if (placement == OverlayPlacement.Center) BdOverlaySpecs.dialogClose else BdOverlaySpecs.sheetClose
                )
                onDismiss()
            }
        }
    }

    Dialog(
        onDismissRequest = close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            window?.setDimAmount(0f)          // our own scrim replaces the platform dim
            window?.setWindowAnimations(-1)   // our own choreography replaces the platform animation
        }
        val focus = LocalFocusManager.current
        LaunchedEffect(gate.closing) { if (gate.closing) focus.clearFocus(force = true) }
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                    .background(Color.Black.copy(alpha = BdOverlayMath.scrimAlpha(1f, BdBlurSupported)))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "Close",
                        onClick = close
                    )
            )
            CompositionLocalProvider(LocalGate provides gate) {
                Box(Modifier.fillMaxSize().imePadding().statusBarsPadding()) { panel(progress, close) }
            }
        }
    }
}

/**
 * Frosted glass dialog. The screen behind blurs and recedes slightly; the panel rises and scales in
 * from 0.94 on a calm spring. Call the `close` passed to [content] from Cancel and after confirm
 * actions: do the real work first, then close, so the animation never delays the work.
 */
@Composable
fun BdDialog(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit
) {
    val reduce = LocalBdReduceMotion.current
    BdOverlayWindow(onDismiss, OverlayPlacement.Center) { progress, close ->
        GlassSurface(
            Modifier
                .align(Alignment.Center)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val p = progress.value
                    alpha = p.coerceIn(0f, 1f)
                    if (!reduce) {
                        val s = BdOverlayMath.dialogScale(p)
                        scaleX = s
                        scaleY = s
                        translationY = (1f - p) * BdOverlaySpecs.DIALOG_RISE_DP.dp.toPx()
                    }
                }
                .consumeTaps(),
            shape = RoundedCornerShape(28.dp),
            level = GlassLevel.Floating,
            elevation = 28.dp
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                content(close)
            }
        }
    }
}

/**
 * Frosted bottom sheet: slides up as one physical layer over the blurred screen. The handle at the
 * top can be dragged down to dismiss (it springs back if released early); the content below it
 * scrolls normally, so no existing scroll or navigation gesture changes.
 */
@Composable
fun BdSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit
) {
    val c = BrainDumpTheme.colors
    val reduce = LocalBdReduceMotion.current
    BdOverlayWindow(onDismiss, OverlayPlacement.Bottom) { progress, close ->
        val scope = rememberCoroutineScope()
        var panelHeight by remember { mutableIntStateOf(0) }
        var drag by remember { mutableFloatStateOf(0f) }

        var settling by remember { mutableStateOf<Job?>(null) }
        fun endDrag(cancelled: Boolean) {
            settling?.cancel()
            if (shouldDismissSheet(drag, panelHeight, cancelled)) {
                close()
            } else {
                settling = scope.launch {
                    animate(
                        initialValue = drag,
                        targetValue = 0f,
                        animationSpec = if (reduce) snap() else spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
                    ) { v, _ -> drag = v }
                }
            }
        }

        GlassSurface(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { panelHeight = it.height }
                .graphicsLayer {
                    translationY = (1f - progress.value) * panelHeight + drag.coerceAtLeast(0f)
                    alpha = (progress.value * 1.6f).coerceIn(0f, 1f)
                }
                .consumeTaps(),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            level = GlassLevel.Floating,
            elevation = 24.dp
        ) {
            Column(Modifier.navigationBarsPadding()) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = { settling?.cancel() },
                                onDragEnd = { endDrag(false) },
                                onDragCancel = { endDrag(true) }
                            ) { change, dy ->
                                change.consume()
                                drag = (drag + dy).coerceAtLeast(0f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .clip(CircleShape)
                            .background(c.textTertiary.copy(alpha = 0.55f))
                    )
                }
                Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
                    content(close)
                }
            }
        }
    }
}

// ---- dialog building blocks (one set, used by every dialog) ----

@Composable
fun BdDialogTitle(text: String) {
    Text(text, style = BrainDumpTheme.type.titleLarge, color = BrainDumpTheme.colors.textPrimary)
}

@Composable
fun BdDialogBody(text: String) {
    Text(text, style = BrainDumpTheme.type.bodyMedium, color = BrainDumpTheme.colors.textSecondary)
}

@Composable
fun BdDialogActions(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

enum class BdDialogButtonStyle { Primary, Secondary, Destructive }

/** Clear hierarchy: Primary is the Ember pill, Secondary is quiet glass, Destructive is danger-tinted glass. */
@Composable
fun BdDialogButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: BdDialogButtonStyle = BdDialogButtonStyle.Secondary,
    enabled: Boolean = true,
    haptic: BdHaptic? = null
) {
    val c = BrainDumpTheme.colors
    val gate = LocalGate.current
    val active = enabled && gate?.closing != true
    val guarded: () -> Unit = { if (gate == null) onClick() else gate.perform(onClick) }
    if (style == BdDialogButtonStyle.Primary) {
        EmberButton(text = text, onClick = guarded, modifier = modifier, enabled = active, haptic = haptic)
        return
    }
    val destructive = style == BdDialogButtonStyle.Destructive
    GlassSurface(
        modifier,
        shape = RoundedCornerShape(50),
        level = GlassLevel.Secondary,
        fill = if (destructive) c.stateDanger.copy(alpha = 0.16f) else null,
        edgeColor = if (destructive) c.stateDanger.copy(alpha = 0.45f) else null,
        elevation = 0.dp,
        onClick = guarded,
        enabled = active,
        role = Role.Button,
        pressedScale = TactileSpecs.BUTTON_SCALE,
        haptic = haptic
    ) {
        Text(
            text,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 20.dp, vertical = 11.dp),
            style = BrainDumpTheme.type.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = if (destructive) c.stateDanger else c.textPrimary,
            maxLines = 1
        )
    }
}
