package org.rotationmusic.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.rotationmusic.app.R
import org.rotationmusic.app.core.Format
import org.rotationmusic.app.core.Session
import org.rotationmusic.app.core.TrackEntry
import org.rotationmusic.app.core.Wrapped
import org.rotationmusic.app.kit.*
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** The story's heaviest letters. */
private fun heavy(size: Float) = Type.face(size, size * 1.1f, FontWeight.ExtraBold)

/** What a card needs to know about the year it is part of. */
data class StoryContext(
    val data: Wrapped,
    /** null while unanswered, then whether the guess was right. */
    val answered: Boolean?,
    val answer: (Boolean) -> Unit,
    /** Moves on without counting the question at all. */
    val skip: () -> Unit,
    val close: () -> Unit,
    val session: Session,
    /** "2 of 2 questions right", or null when nothing was asked. */
    val scoreLine: String? = null,
)

/**
 * One screen of the story. [music] is set on the five cards that bring a song
 * with them; the rest let whatever is playing run on.
 */
class StoryCard(
    val music: TrackEntry? = null,
    val isQuestion: Boolean = false,
    /** The last card stays put: it holds the picture and the buttons. */
    val isFinale: Boolean = false,
    val content: @Composable (StoryContext) -> Unit,
) {
    /** Cards holding something to press keep their touches; the rest let
     *  them through to the page behind, which does the stepping. */
    val wantsTouches: Boolean get() = isQuestion || isFinale
}

fun storyCards(data: Wrapped): List<StoryCard> {
    val cards = mutableListOf<StoryCard>()
    val artists = data.artists
    val tracks = data.tracks
    val albums = data.albums

    cards += StoryCard(music = openingTrack(data)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally,
               verticalArrangement = Arrangement.spacedBy(12.dp)) {
            androidx.compose.foundation.text.BasicText(
                "${data.year}", style = heavy(96f).copy(brush = Brush.linearGradient(listOf(Accent, AccentAlt))),
            )
            StoryTitle(stringResource(R.string.story_intro))
            StorySub(stringResource(R.string.story_intro_sub))
        }
    }

    cards += StoryCard {
        Column(horizontalAlignment = Alignment.CenterHorizontally,
               verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StoryKicker(stringResource(R.string.story_minutes))
            CountUp(data.summary.seconds / 60)
            StorySub(stringResource(R.string.story_minutes_sub)
                .format(Format.number(data.summary.plays),
                        Format.number(data.summary.activeDays)))
        }
    }

    val first = artists.firstOrNull()
    if (artists.size >= 4 && first != null) {
        val decoys = decoys(artists.drop(1).map { it.name }, 3)
        cards += StoryCard(isQuestion = true) { context ->
            QuizCard(stringResource(R.string.story_quiz_artist),
                     first.name, decoys, numeric = false, context = context)
        }
        cards += StoryCard(music = data.artistTrack) { context ->
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                   verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Artwork(first.art, first.name, 200.dp, context.session, round = true)
                StoryKicker(stringResource(R.string.story_artist_one))
                StoryTitle(first.name)
                StorySub("${Format.number(first.plays)} " +
                    stringResource(R.string.unit_plays) + " · " +
                    stringResource(R.string.story_devotion).format(data.devotion))
            }
        }
    }

    if (artists.isNotEmpty()) {
        cards += StoryCard { context ->
            StoryList(stringResource(R.string.card_artists), context.session,
                artists.take(5).map {
                    StoryRow(it.name,
                             "${Format.number(it.plays)} " +
                                 stringResource(R.string.unit_plays),
                             it.art, round = true)
                })
        }
    }

    val best = tracks.firstOrNull()
    if (tracks.size >= 2 && best != null) {
        cards += StoryCard(isQuestion = true) { context ->
            QuizCard(stringResource(R.string.story_quiz_plays),
                     "${best.plays}", guesses(best.plays),
                     numeric = true, context = context)
        }
        cards += StoryCard(music = best) { context ->
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                   verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Artwork(best.art, best.title, 200.dp, context.session)
                StoryKicker(stringResource(R.string.story_track_one))
                StoryTitle(best.title)
                StorySub("${best.artist} · ${Format.number(best.plays)} " +
                    stringResource(R.string.unit_plays))
            }
        }
    }

    if (tracks.isNotEmpty()) {
        cards += StoryCard { context ->
            StoryList(stringResource(R.string.card_tracks), context.session,
                tracks.take(5).map { StoryRow(it.title, it.artist, it.art) })
        }
    }

    val top = albums.firstOrNull()
    val otherAlbums = albums.map { it.name }.distinct().filter { it != top?.name }
    if (otherAlbums.size >= 3 && top != null) {
        val decoys = decoys(otherAlbums, 3)
        cards += StoryCard(isQuestion = true) { context ->
            QuizCard(stringResource(R.string.story_quiz_album),
                     top.name, decoys, numeric = false, context = context)
        }
        cards += StoryCard(music = data.albumTrack) { context ->
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                   verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Artwork(top.art, top.name, 200.dp, context.session)
                StoryKicker(stringResource(R.string.story_album_one))
                StoryTitle(top.name)
                StorySub(listOfNotNull(top.artist,
                    "${Format.number(top.plays)} " + stringResource(R.string.unit_plays))
                    .joinToString(" · "))
            }
        }
    }

    if (albums.isNotEmpty()) {
        cards += StoryCard { context ->
            StoryList(stringResource(R.string.card_albums), context.session,
                albums.take(5).map { StoryRow(it.name, it.artist.orEmpty(), it.art) })
        }
    }

    val genre = data.genres.firstOrNull()
    if (genre != null || data.clock.peakHour != null) {
        cards += StoryCard(music = data.genreTrack) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                   verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (genre != null) {
                    StoryKicker(stringResource(R.string.story_genre))
                    StoryTitle(genre.name)
                }
                data.clock.peakHour?.let { hour ->
                    Spacer(Modifier.height(10.dp))
                    StoryKicker(stringResource(R.string.story_hour))
                    Text(Format.hour(hour), style = heavy(62f), color = Color.White)
                }
            }
        }
    }

    if (data.streak > 0) {
        cards += StoryCard {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                   verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StoryKicker(stringResource(R.string.story_streak))
                CountUp(data.streak, grouping = false)
                StorySub(stringResource(R.string.days_count).format(data.streak))
            }
        }
    }

    if (data.discoveries.isNotEmpty()) {
        cards += StoryCard {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                   verticalArrangement = Arrangement.spacedBy(14.dp)) {
                StoryKicker(stringResource(R.string.story_new))
                FlowRowChips(data.discoveries.take(8).map { it.name })
            }
        }
    }

    data.previous?.takeIf { it.plays > 0 }?.let { previous ->
        val delta = ((data.summary.plays - previous.plays) * 100f / previous.plays).roundToInt()
        cards += StoryCard {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                   verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StoryKicker(stringResource(R.string.story_previous).format(previous.year))
                Text("${if (delta >= 0) "+" else ""}${Format.number(delta)} %", style = heavy(62f), color = Color.White)
                StorySub("${Format.number(previous.plays)} → " +
                    "${Format.number(data.summary.plays)} " +
                    stringResource(R.string.unit_plays))
            }
        }
    }

    cards += StoryCard(isFinale = true) { context -> StoryFinale(data, context) }
    return cards
}

/* ── Choosing ─────────────────────────────────────────────────── */

/** The opening song: not the winner, and not its artist's either. */
private fun openingTrack(data: Wrapped): TrackEntry? {
    val banned = setOfNotNull(data.tracks.firstOrNull()?.id, data.artistTrack?.id, data.albumTrack?.id)
    return data.tracks.filterNot { it.id in banned }.randomOrNull()
        ?: data.tracks.firstOrNull()
}

/** Three other names, spread over the list so the answer is not obvious. */
private fun decoys(names: List<String>, count: Int): List<String> {
    val unique = names.distinct()
    if (unique.size <= count) return unique
    val step = (unique.size / count).coerceAtLeast(1)
    return unique.filterIndexed { index, _ -> index % step == 0 }.take(count)
}

/** Plausible wrong counts around the real one. */
private fun guesses(real: Int): List<String> =
    listOf(0.45, 0.7, 1.6, 2.3)
        .map { (real * it).roundToInt().coerceAtLeast(1) }
        .filter { it != real }
        .distinct().take(3).map { "$it" }

/* ── The pieces a card is made of ─────────────────────────────── */

@Composable
fun StoryTitle(text: String) = Text(text, style = heavy(34f), color = Color.White, align = TextAlign.Center)

@Composable
fun StoryKicker(text: String) = Text(text.uppercase(), style = Type.caption.semibold(), color = Color.White.copy(alpha = 0.7f), align = TextAlign.Center)

@Composable
fun StorySub(text: String) = Text(text, style = Type.callout, color = Color.White.copy(alpha = 0.78f), align = TextAlign.Center)

/** A number that arrives rather than appears. */
@Composable
fun CountUp(target: Int, grouping: Boolean = true) {
    var shown by remember(target) { mutableIntStateOf(0) }
    LaunchedEffect(target) {
        val steps = 34
        for (step in 0..steps) {
            val share = step.toFloat() / steps
            // Fast at first, gentle at the end.
            shown = (target * (1 - (1 - share).pow(3))).roundToInt()
            delay(35)
        }
        shown = target
    }
    Text(if (grouping) Format.number(shown) else "$shown", style = heavy(70f).digits(), color = Color.White)
}

data class StoryRow(val name: String, val meta: String, val art: String?,
                    val round: Boolean = false)

@Composable
fun StoryList(title: String, session: Session, rows: List<StoryRow>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StoryKicker(title)
        rows.forEachIndexed { index, row ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${index + 1}", Modifier.width(18.dp), Type.mono, Color.White.copy(alpha = 0.55f), align = TextAlign.End)
                Artwork(row.art, row.name, 48.dp, session, round = row.round)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(row.name, style = Type.body, color = Color.White, maxLines = 1)
                    Text(row.meta, style = Type.caption, color = Color.White.copy(alpha = 0.65f), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun FlowRowChips(names: List<String>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        names.forEach { name ->
            Text(name, Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).padding(horizontal = 14.dp, vertical = 7.dp), Type.subheadline, Color.White, maxLines = 1)
        }
    }
}

/** A question, and what happens when it is answered. */
@Composable
fun QuizCard(question: String, right: String, others: List<String>, numeric: Boolean, context: StoryContext) {
    val options = remember(question) { (others + right).shuffled() }
    var picked by remember(question) { mutableStateOf<String?>(null) }

    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(question, style = Type.face(26f, 31f, FontWeight.SemiBold), color = Color.White, align = TextAlign.Center)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            (if (numeric) options.chunked(2) else options.map { listOf(it) }).forEach { line ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    line.forEach { option ->
                        val shape = RoundedCornerShape(14.dp)
                        val solved = picked != null && option == right
                        Text(
                            option,
                            // The whole tile answers, not only the word on it.
                            Modifier.weight(1f).clip(shape)
                                .background(if (solved) Color(0xFF2AD4A4) else if (option == picked) Accent.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.1f))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), shape)
                                .tap(picked == null) { picked = option; context.answer(option == right) }
                                .padding(horizontal = 12.dp, vertical = 15.dp),
                            Type.body, if (solved) Color(0xFF06231C) else Color.White, maxLines = 1, align = TextAlign.Center,
                        )
                    }
                }
            }
        }
        if (picked != null) Text(stringResource(if (picked == right) R.string.story_right else R.string.story_wrong), style = Type.headline, color = Color.White)
        else Text(stringResource(R.string.story_skip), Modifier.tap { context.skip() }.padding(6.dp), Type.footnote, Color.White.copy(alpha = 0.55f))
    }
}

/** The last card: the picture, a way to share it, and a way out. */
@Composable
fun StoryFinale(data: Wrapped, context: StoryContext) {
    val android = LocalContext.current
    val scope = rememberCoroutineScope()
    var card by remember { mutableStateOf<Bitmap?>(null) }
    val labels = cardLabels(data.year)
    val name = data.user?.name ?: context.session.me?.user?.name.orEmpty()

    LaunchedEffect(data.year) {
        // The artwork has to be in hand before drawing: the card is painted
        // in one pass and cannot wait for a download.
        val cover = loadArtwork(android, context.session, data.artists.firstOrNull()?.art)
        card = withContext(Dispatchers.Default) { renderShareCard(android, data, name, cover, labels) }
    }

    // The cap keeps a tablet from drawing a button the whole width of the screen.
    Column(Modifier.widthIn(max = 420.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        StoryKicker(stringResource(R.string.story_end).format(data.year))
        context.scoreLine?.let { Text(it, style = Type.title3, color = Color.White, align = TextAlign.Center) }
        Box(Modifier.heightIn(max = 360.dp).aspectRatio(1080f / 1920f, matchHeightConstraintsFirst = true).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            val shown = card
            if (shown == null) Spinner(28.dp) else Image(remember(shown) { shown.asImageBitmap() }, null, Modifier.fillMaxSize())
        }
        ProminentButton(stringResource(R.string.wrapped_share), Modifier.fillMaxWidth(), Icons.share, enabled = card != null) {
            card?.let { scope.launch { shareBitmap(android, it, data.year) } }
        }
        WrappedPlaylistButton(data, context.session, onDark = true, modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.story_close), Modifier.tap { context.close() }.padding(8.dp), Type.callout, Color.White.copy(alpha = 0.7f))
    }
}

/** The confetti of a right answer, taken down again after a moment: one drawing with one clock. */
@Composable
fun Confetti() {
    val time = remember { mutableFloatStateOf(0f) }
    var gone by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (time.floatValue < 3_600f) time.floatValue = (withFrameMillis { it } - start).toFloat()
        gone = true
    }
    if (gone) return
    val colours = listOf(Accent, AccentAlt, Color(0xFF2AD4A4), Color(0xFFFFD166), Color.White)
    Canvas(Modifier.fillMaxSize()) {
        repeat(70) { index ->
            // Every bit's path comes from its number, not from a fresh roll.
            val span = 1500f + wobble(index, 0.71f) * 1200f
            val part = (time.floatValue - (index % 12) * 30f) / span
            if (part <= 0f || part >= 1f) return@repeat
            val at = Offset(size.width * wobble(index, 0.13f), size.height * (-0.05f + 1.15f * part))
            val bit = Size(9.dp.toPx(), 14.dp.toPx())
            rotate((180f + wobble(index, 0.37f) * 440f) * part, at) {
                drawRoundRect(colours[index % colours.size], at - Offset(bit.width / 2, bit.height / 2), bit, CornerRadius(2.dp.toPx()))
            }
        }
    }
}

/** One piece of artwork as a bitmap to paint with. */
suspend fun loadArtwork(context: android.content.Context, session: Session, art: String?): Bitmap? {
    val url = session.source?.artworkUrl(art, 600) ?: return null
    val request = ImageRequest.Builder(context).data(url).allowHardware(false).build()
    return SingletonImageLoader.get(context).execute(request).image?.toBitmap()
}

private fun wobble(index: Int, salt: Float): Float {
    val value = sin(index * 12.9898 + salt * 78.233) * 43758.5453
    return (value - floor(value)).toFloat()
}
