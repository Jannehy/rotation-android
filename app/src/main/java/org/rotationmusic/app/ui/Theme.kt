package org.rotationmusic.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import org.rotationmusic.app.R
import org.rotationmusic.app.kit.KitTheme
import org.rotationmusic.app.kit.KitWords
import org.rotationmusic.app.kit.LocalKitWords

/**
 * The colours Rotation can wear. Ready-made ones rather than a free colour
 * picker: an accent has to carry text on it and stand apart from the surface
 * behind it, and a free choice loses that faster than it looks.
 */
enum class Wear(val id: String, val accent: Color, val second: Color, val deep: Color) {
    SUNSET("sunset", Color(0xFFFF5A3C), Color(0xFF7C6CFF), Color(0xFFB3234A)),
    MINT("mint", Color(0xFF2AD4A4), Color(0xFF4AA8FF), Color(0xFF0F766E)),
    VIOLET("violet", Color(0xFFA06BFF), Color(0xFFFF6BD6), Color(0xFF6C2BD9)),
    OCEAN("ocean", Color(0xFF3F9DFF), Color(0xFF22D3EE), Color(0xFF1D4ED8)),
    GOLD("gold", Color(0xFFF0B429), Color(0xFFFF7A45), Color(0xFFB45309)),
    ROSE("rose", Color(0xFFFF5D8F), Color(0xFFFFA26B), Color(0xFFC2185B));

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id } ?: SUNSET
    }
}

/** The colours in force; every composable that draws with them redraws when they change. */
private var wear by mutableStateOf(Wear.SUNSET)

val Accent: Color get() = wear.accent
val AccentAlt: Color get() = wear.second
val Deep: Color get() = wear.deep
/** What stands on the accent: black, as in the iPhone app – every one of the six carries it. */
val OnAccent = Color.Black

@Composable
fun RotationTheme(accent: String, content: @Composable () -> Unit) {
    if (wear.id != accent) wear = Wear.of(accent)
    KitTheme(Accent, OnAccent) {
        CompositionLocalProvider(
            LocalKitWords provides KitWords(
                stringResource(R.string.back), stringResource(R.string.story_close),
                stringResource(R.string.detail_close), stringResource(R.string.clear)),
            content = content,
        )
    }
}
