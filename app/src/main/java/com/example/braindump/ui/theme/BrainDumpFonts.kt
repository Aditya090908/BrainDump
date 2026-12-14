package com.example.braindump.ui.theme

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/**
 * Newsreader (expressive headings, thought content) and Geist (interface text).
 *
 * The font files are not bundled in the repository yet. To use them, add static TTFs to
 * app/src/main/res/font/ with exactly these names:
 *   newsreader_regular.ttf, newsreader_medium.ttf,
 *   geist_regular.ttf, geist_medium.ttf, geist_semibold.ttf
 * Fonts are looked up by name at runtime. Until the files exist, the app falls back to the
 * system serif / sans-serif families, so the project compiles and runs either way.
 */
@Immutable
class BdFonts(val serif: FontFamily, val sans: FontFamily)

@Composable
fun rememberBdFonts(): BdFonts {
    val context = LocalContext.current
    return remember(context) { loadBdFonts(context) }
}

private fun loadBdFonts(context: Context): BdFonts {
    fun family(
        base: String,
        weights: List<Pair<String, FontWeight>>,
        fallback: FontFamily
    ): FontFamily {
        val fonts = weights.mapNotNull { (suffix, weight) ->
            val id = context.resources.getIdentifier(
                "${base}_$suffix", "font", context.packageName
            )
            if (id != 0) Font(id, weight) else null
        }
        return if (fonts.isEmpty()) fallback else FontFamily(fonts)
    }

    return BdFonts(
        serif = family(
            "newsreader",
            listOf("regular" to FontWeight.Normal, "medium" to FontWeight.Medium),
            FontFamily.Serif
        ),
        sans = family(
            "geist",
            listOf(
                "regular" to FontWeight.Normal,
                "medium" to FontWeight.Medium,
                "semibold" to FontWeight.SemiBold
            ),
            FontFamily.SansSerif
        )
    )
}
