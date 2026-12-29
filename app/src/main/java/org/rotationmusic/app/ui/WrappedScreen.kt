package org.rotationmusic.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.rotationmusic.app.R
import org.rotationmusic.app.core.*
import org.rotationmusic.app.kit.*
import kotlin.math.roundToInt

@Composable
fun WrappedScreen(session: Session) {
    var year by remember(session.whose) { mutableStateOf<Int?>(null) }
    val user = session.viewing?.id
    val answer = rememberAnswer(session, "wrapped-${session.whose}-${year ?: "now"}", Wrapped.serializer()) { it.wrapped(year, user) }
    val sheets = LocalSheets.current
    val plays = stringResource(R.string.plays_count)
    val data = answer.value
    val card = remember { ShareCardState(session.settings.cardTheme) }

    Page(stringResource(R.string.nav_wrapped), refresh = answer.again, spacing = 16.dp) {
        if (data == null) {
            item(key = "waiting") { Waiting(session, answer.asking) }
            return@Page
        }
        session.trouble?.let { item(key = "offline") { OfflineNote(it) } }
        item(key = "year") { YearMenu(data) { year = it } }
        if (!data.hasData) {
            item(key = "none") { Note(stringResource(R.string.wrapped_none)) }
            return@Page
        }
        val range = data.year.toString()
        // The page is here all year; only the story steps forward in
        // December – or whenever it is asked to.
        if (session.me?.season?.open == true || session.storyAllYear) item(key = "story") {
            ProminentButton(stringResource(R.string.story_start), icon = Icons.play) { sheets.showStory(session, data) }
        }
        item(key = "hero") { Hero(data) }
        data.artists.firstOrNull()?.let { artist -> item(key = "artist") { ArtistOfTheYear(data, artist, session) { sheets.showDetail(session, DetailTarget("artist", artist.id, range)) } } }
        if (data.tracks.isNotEmpty()) item(key = "tracks") {
            val top = data.tracks.take(5)
            TopCard(stringResource(R.string.card_tracks), session, top.map { TopItem(it.title, it.artist, it.art, it.plays, share(it.plays, top.first().plays)) }) {
                sheets.showDetail(session, DetailTarget("track", top[it].id, range))
            }
        }
        if (data.albums.isNotEmpty()) item(key = "albums") {
            val top = data.albums.take(5)
            TopCard(stringResource(R.string.card_albums), session, top.map { TopItem(it.name, it.artist.orEmpty(), it.art, it.plays, share(it.plays, top.first().plays)) }) {
                sheets.showDetail(session, DetailTarget("album", top[it].id, range))
            }
        }
        item(key = "months") {
            var selected by remember(data.year, session.whose) { mutableStateOf<Int?>(null) }
            RotationCard(stringResource(R.string.wrapped_months)) {
                MonthBars(data.months, selected ?: data.topMonth?.month, { selected = it }) { plays.format(it) }
            }
        }
        item(key = "facts") {
            RotationCard(stringResource(R.string.wrapped_year)) {
                data.firstPlay?.let { Fact(stringResource(R.string.wrapped_first), "${it.title} — ${it.artist}") }
                Fact(stringResource(R.string.wrapped_streak), stringResource(R.string.days_count).format(data.streak))
                data.clock.peakHour?.let { Fact(stringResource(R.string.wrapped_hour), Format.hour(it)) }
                if (data.discoveries.isNotEmpty()) Fact(stringResource(R.string.wrapped_new), data.discoveries.take(3).joinToString(", ") { it.name })
            }
        }
        // Only where there is something to write: a friend's year is not
        // ours to put into playlists, and the demo has no library.
        if (data.playlist != null) item(key = "playlist") {
            RotationCard(stringResource(R.string.wrapped_playlist_card)) { WrappedPlaylistButton(data, session) }
        }
        item(key = "share") { ShareSection(data, session, card) }
    }
}

/** The year on show; with more than one, a menu to change it. */
@Composable
private fun YearMenu(data: Wrapped, onChoose: (Int) -> Unit) {
    val palette = LocalPalette.current
    val overlay = LocalOverlay.current
    val anchor = rememberAnchor()
    if (data.years.size < 2) {
        Text("${data.year}", style = Type.headline)
        return
    }
    Row(
        Modifier.tapFade { overlay.menu(anchor, data.years.map { year -> MenuItem("$year", checked = year == data.year) { onChoose(year) } }) }.anchor(anchor).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${data.year}", style = Type.body, color = palette.accent)
        Symbol(Icons.upDown, 18.dp, palette.accent)
    }
}

@Composable
private fun Hero(data: Wrapped) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Accent, Deep, AccentAlt))).padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.plays_count).format(data.summary.plays), style = Type.rounded(42f, 48f), color = Color.White)
        Text(
            "${Format.duration(data.summary.seconds)} · " + stringResource(R.string.artists_count).format(data.summary.artists),
            style = Type.subheadline, color = Color.White.copy(alpha = 0.85f),
        )
        data.previous?.takeIf { it.plays > 0 }?.let { previous ->
            val delta = ((data.summary.plays - previous.plays) * 100f / previous.plays).roundToInt()
            Text(
                "${if (delta >= 0) "+" else ""}$delta% " + stringResource(R.string.wrapped_compared).format(previous.year),
                style = Type.footnote, color = Color.White.copy(alpha = 0.75f),
            )
        }
    }
}

@Composable
private fun ArtistOfTheYear(data: Wrapped, artist: ArtistEntry, session: Session, onClick: () -> Unit) {
    val palette = LocalPalette.current
    RotationCard(stringResource(R.string.wrapped_artist)) {
        Row(Modifier.fillMaxWidth().tapFade(onClick), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(artist.art, artist.name, 72.dp, session, round = true)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(artist.name, style = Type.title3.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 2)
                Text(stringResource(R.string.plays_count).format(artist.plays), style = Type.footnote, color = palette.secondary)
                Text(stringResource(R.string.wrapped_devotion).format(data.devotion), style = Type.caption, color = palette.tertiary)
            }
            Symbol(Icons.chevronRight, 18.dp, palette.tertiary)
        }
    }
}

@Composable
private fun Fact(label: String, value: String) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(label, style = Type.caption, color = LocalPalette.current.secondary)
    Text(value, style = Type.subheadline)
}

/** The words on the card, in the app's language. */
@Composable
fun cardLabels(year: Int) = CardLabels(
    "${stringResource(R.string.wrapped_year)} $year", stringResource(R.string.card_artists), stringResource(R.string.card_tracks),
    stringResource(R.string.card_minutes), stringResource(R.string.card_topgenre),
)

/** The card as drawn, kept by the page: scrolling it off the screen and back does not draw it again. */
private class ShareCardState(theme: String) {
    var theme by mutableStateOf(CardTheme.entries.firstOrNull { it.id == theme } ?: CardTheme.SUNSET)
    var picture by mutableStateOf<Bitmap?>(null)
    /** What [picture] was drawn from. */
    var drawnFrom: Any? = null
}

/** The picture last, with its colours and its button right there. */
@Composable
private fun ShareSection(data: Wrapped, session: Session, card: ShareCardState) {
    val context = LocalContext.current
    val palette = LocalPalette.current
    val scope = rememberCoroutineScope()
    val labels = cardLabels(data.year)
    val name = data.user?.name ?: session.me?.user?.name.orEmpty()
    val theme = card.theme

    // Once per year and colour, not on every redraw. The artwork has to be in
    // hand before drawing: the card is painted in one pass and cannot wait for a download.
    LaunchedEffect(data, theme, session.source) {
        val from = listOf(data, theme, name, session.source)
        if (card.drawnFrom == from) return@LaunchedEffect
        val cover = loadArtwork(context, session, data.artists.firstOrNull()?.art)
        card.picture = withContext(Dispatchers.Default) { renderShareCard(context, data, name, cover, labels, theme) }
        card.drawnFrom = from
    }

    Card(spacing = 14.dp) {
        Kicker(stringResource(R.string.wrapped_to_share))
        // What you see is what gets shared: the same bitmap.
        Box(Modifier.fillMaxWidth().aspectRatio(1080f / 1920f).clip(RoundedCornerShape(18.dp)).background(palette.fill), contentAlignment = Alignment.Center) {
            val shown = card.picture
            if (shown == null) Spinner(30.dp) else Image(remember(shown) { shown.asImageBitmap() }, null, Modifier.fillMaxSize())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            CardTheme.entries.forEach { option -> Swatch(option, option == theme) { card.theme = option; session.settings.cardTheme = option.id } }
            Spacer(Modifier.weight(1f))
            card.picture?.let { bitmap ->
                val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                Row(
                    Modifier.pressFade(touch, 0.7f).clip(CircleShape).background(palette.accent).tap(touch) { scope.launch { shareBitmap(context, bitmap, data.year) } }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Symbol(Icons.share, 17.dp, palette.onAccent)
                    Text(stringResource(R.string.wrapped_share), style = Type.footnote.semibold(), color = palette.onAccent, maxLines = 1)
                }
            }
        }
    }
}

/** One colour choice for the card: the gradient itself, as a circle. */
@Composable
private fun Swatch(theme: CardTheme, chosen: Boolean, onSelect: () -> Unit) {
    val name = stringResource(theme.title)
    Box(
        Modifier.semantics { contentDescription = name; selected = chosen; role = Role.RadioButton }.tapFade(onSelect)
            .border(if (chosen) 2.dp else 0.dp, if (chosen) LocalPalette.current.label else Color.Transparent, CircleShape).padding(4.dp)
            .size(28.dp).clip(CircleShape).background(remember(theme) { Brush.linearGradient(theme.stops.map { Color(it) }) }),
    )
}
