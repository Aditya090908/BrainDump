package com.example.braindump.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.braindump.ui.motion.BdMotion
import com.example.braindump.ui.motion.motionSpec
import com.example.braindump.ui.theme.BrainDumpTheme

/** Glass card for a saved thought: Newsreader text, time label and an animated favourite star. */
@Composable
fun ThoughtGlassCard(
    text: String,
    meta: String,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = BrainDumpTheme.colors
    val t = BrainDumpTheme.type
    GlassSurface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(Modifier.animateContentSize(motionSpec(BdMotion.settleSpring()))
            .padding(start = 18.dp, end = 8.dp, top = 16.dp, bottom = 4.dp)) {
            Text(
                text = text,
                style = t.thought,
                color = c.textPrimary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(meta, style = t.labelMedium, color = c.textTertiary)
                FavoriteStarButton(isFavorite = isFavorite, onClick = onToggleFavorite)
            }
        }
    }
}
