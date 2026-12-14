package com.example.braindump.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.braindump.ui.motion.BdMotion
import com.example.braindump.ui.motion.motionSpec
import com.example.braindump.ui.motion.BdHaptic
import com.example.braindump.ui.motion.TactileSpecs
import com.example.braindump.ui.motion.rememberTactileState
import com.example.braindump.ui.motion.tactile
import com.example.braindump.ui.motion.tactileClickable
import com.example.braindump.ui.theme.BrainDumpTheme
import kotlin.math.roundToInt

data class BdNavItem(val label: String, val icon: ImageVector)

/**
 * Floating glass navigation bar. One Ember pill slides (spring) between destinations behind the
 * icons; icon and label colours animate, the selected icon grows slightly and each item springs
 * down while pressed.
 */
@Composable
fun BdNavBar(
    items: List<BdNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = BrainDumpTheme.colors
    val density = LocalDensity.current
    var rowWidthPx by remember { mutableStateOf(0) }
    val pillWidth = 56.dp
    val pillShape = RoundedCornerShape(22.dp)

    // Centre of the selected item, then the pill's left edge.
    val itemWidthPx = if (items.isEmpty()) 0f else rowWidthPx.toFloat() / items.size
    val pillWidthPx = with(density) { pillWidth.toPx() }
    val targetX = itemWidthPx * selectedIndex + (itemWidthPx - pillWidthPx) / 2f
    val pillX by animateFloatAsState(
        targetValue = targetX,
        animationSpec = motionSpec(BdMotion.settleSpring()),
        label = "navPill"
    )

    Box(
        modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 12.dp)
    ) {
        GlassSurface(
            Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(30.dp),
            fill = c.navFill,
            elevation = 12.dp
        ) {
            Box(Modifier.fillMaxWidth().padding(8.dp)) {
                if (rowWidthPx > 0 && items.isNotEmpty()) {
                    Box(
                        Modifier
                            .offset { IntOffset(pillX.roundToInt(), 0) }
                            .width(pillWidth)
                            .height(32.dp)
                            .clip(pillShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(c.emberStart.copy(alpha = 0.42f), c.emberEnd.copy(alpha = 0.20f))
                                )
                            )
                            .border(
                                1.dp,
                                Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.35f), Color.Transparent)),
                                pillShape
                            )
                    )
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .onSizeChanged { rowWidthPx = it.width },
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    items.forEachIndexed { index, item ->
                        NavItem(
                            item = item,
                            selected = index == selectedIndex,
                            onClick = { onSelect(index) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavItem(item: BdNavItem, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val c = BrainDumpTheme.colors
    val tactile = rememberTactileState()
    val tint by animateColorAsState(
        targetValue = if (selected) c.textPrimary else c.textTertiary,
        animationSpec = motionSpec(BdMotion.base()),
        label = "navTint"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.1f else 1f,
        animationSpec = motionSpec(BdMotion.popSpring()),
        label = "navIconScale"
    )
    Column(
        modifier = modifier
            .tactile(tactile, true, TactileSpecs.NAV_SCALE)
            .semantics {
                this.selected = selected
                contentDescription = item.label
            }
            .tactileClickable(
                role = Role.Tab,
                haptic = if (selected) null else BdHaptic.Select,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(Modifier.width(56.dp).height(32.dp), contentAlignment = Alignment.Center) {
            Icon(
                item.icon,
                contentDescription = null,
                modifier = Modifier
                    .size(24.dp)
                    .graphicsLayer {
                        scaleX = iconScale
                        scaleY = iconScale
                    },
                tint = tint
            )
        }
        Text(item.label, style = BrainDumpTheme.type.labelSmall, color = tint, maxLines = 1)
    }
}
