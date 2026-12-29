package org.rotationmusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlinx.serialization.KSerializer
import org.rotationmusic.app.R
import org.rotationmusic.app.core.Format
import org.rotationmusic.app.core.Period
import org.rotationmusic.app.core.Session
import org.rotationmusic.app.core.Source
import org.rotationmusic.app.kit.*

/** What a page shows: the last answer, whether one is still being waited for, and a way to ask again. */
class Answer<T>(val value: T?, val asking: Boolean, val again: suspend () -> Unit)

/**
 * The answer kept under [key], asked for anew when the key changes or the app
 * has been away for a while. While another key's answer is on its way the one
 * before stays, as on the iPhone; [keepOld] says whether that makes sense.
 */
@Composable
fun <T : Any> rememberAnswer(
    session: Session, key: String, type: KSerializer<T>, keepOld: Boolean = true, fetch: suspend (Source) -> T,
): Answer<T> {
    val now = session.answers.get<T>(key)
    var before by remember { mutableStateOf<T?>(null) }
    if (now != null && before !== now) SideEffect { before = now }
    var asking by remember { mutableStateOf(true) }
    val latest by rememberUpdatedState(fetch)
    val source = session.source
    val ask: suspend () -> Unit = {
        if (source != null) {
            session.perform { latest(source) }?.let { session.answers.keep(key, type, it, !session.isDemo) }
        }
    }
    LaunchedEffect(key, session.round, source) {
        asking = true
        if (!session.isDemo) session.answers.recall(key, type)
        ask()
        asking = false
    }
    return Answer(now ?: if (keepOld) before else null, asking, ask)
}

/** Whose numbers: part of every answer's key. */
val Session.whose: String get() = viewing?.id ?: "me"

/** A card, the way every screen in Rotation uses one. */
@Composable
fun RotationCard(title: String? = null, modifier: Modifier = Modifier, action: CardAction? = null, content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalPalette.current
    Card(modifier, spacing = 12.dp) {
        if (title != null || action != null) {
            // Title and buttons wrap instead of squeezing: on a narrow phone
            // three items in one row turn the words into vertical letters.
            FlowRow(
                Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(6.dp), itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (title != null) Text(title, Modifier.padding(end = 10.dp), Type.subheadline.semibold())
                action?.let { deed ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        deed.secondary?.let { label ->
                            Text(label, Modifier.tap { deed.onSecondary?.invoke() }.padding(vertical = 6.dp), Type.caption, palette.secondary, maxLines = 1)
                        }
                        TintedButton(deed.title, height = 30.dp, busy = deed.busy, onClick = deed.onRun)
                    }
                }
            }
        }
        content()
    }
}

/** Something a card offers next to its title – the playlist button uses it. */
class CardAction(
    val title: String, val busy: Boolean = false, val secondary: String? = null,
    val onRun: () -> Unit, val onSecondary: (() -> Unit)? = null,
)

/** The small capitals over a section or under a number. */
@Composable
fun Kicker(text: String, modifier: Modifier = Modifier, color: Color = LocalPalette.current.secondary) =
    Text(text.uppercase(), modifier, Type.caption2.semibold(), color, maxLines = 1)

private val TileShape = RoundedCornerShape(14.dp)

/** One of the headline numbers above the fold. */
@Composable
fun StatTile(value: String, label: String, accent: Boolean = false, modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Column(modifier.clip(TileShape).background(palette.card).padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // A long number gets smaller rather than losing its end.
        BasicText(
            value, Modifier.fillMaxWidth().height(34.dp).wrapContentHeight(Alignment.CenterVertically),
            style = Type.rounded(28f, 34f).copy(color = if (accent) palette.accent else palette.label), maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(16.sp, 28.sp, 1.sp),
        )
        Kicker(label)
    }
}

/** Tiles in twos. */
@Composable
fun Tiles(tiles: List<Triple<String, String, Boolean>>) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (value, label, accent) -> StatTile(value, label, accent, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun PeriodChips(selected: Period, onSelect: (Period) -> Unit) {
    Row(
        Modifier.bleed().horizontalScroll(rememberScrollState()).padding(horizontal = PageSide),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) { Period.entries.forEach { period -> Chip(stringResource(period.label), period == selected) { onSelect(period) } } }
}

/** Cover art from the server, or a coloured stand-in – as in the demo. */
@Composable
fun Artwork(art: String?, name: String, size: Dp, session: Session, round: Boolean = false) {
    val shape = if (round) CircleShape else RoundedCornerShape(size * 0.18f)
    val context = LocalContext.current
    val url = remember(art, size, session.source) { session.source?.artworkUrl(art, (size.value * 3).toInt()) }
    Box(Modifier.size(size).clip(shape).background(remember(name) { placeholderBrush(name) }), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = Type.face(size.value * 0.4f).semibold(), color = Color.White.copy(alpha = 0.85f))
        if (url != null) AsyncImage(remember(url) { ImageRequest.Builder(context).data(url).crossfade(180).build() }, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}

/** A stable colour per name, so artwork-less entries still look deliberate. */
fun placeholderBrush(text: String): Brush {
    var hash = 5381L
    text.forEach { hash = (hash * 33 + it.code) and 0xFFFFFFFFL }
    val hue = (hash % 360).toFloat()
    return Brush.linearGradient(listOf(Color.hsv(hue, 0.55f, 0.55f), Color.hsv((hue + 28f) % 360f, 0.65f, 0.32f)))
}

class TopItem(
    val title: String, val subtitle: String, val art: String?, val plays: Int, val share: Float, val round: Boolean = false,
)

/** One line of a top list: rank, artwork, name, count, and a share bar. */
@Composable
fun TopRow(rank: Int, item: TopItem, session: Session, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Column(Modifier.fillMaxWidth().tapFade(onClick), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            Text("$rank", Modifier.width(18.dp), Type.caption.digits(), palette.tertiary, align = TextAlign.End)
            Artwork(item.art, item.title, 40.dp, session, item.round)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(item.title, style = Type.subheadline, maxLines = 1)
                Text(item.subtitle, style = Type.caption, color = palette.secondary, maxLines = 1)
            }
            Text(Format.number(item.plays), style = Type.caption.digits(), color = palette.secondary)
        }
        val part = item.share.coerceIn(0.005f, 1f)
        Box(Modifier.fillMaxWidth().height(2.dp).drawBehind {
            drawRoundRect(palette.accent, Offset.Zero, Size(size.width * part, size.height), CornerRadius(size.height / 2), alpha = 0.55f)
        })
    }
}

@Composable
fun TopCard(title: String, session: Session, items: List<TopItem>, action: CardAction? = null, onClick: (Int) -> Unit) {
    RotationCard(title, action = action) {
        if (items.isEmpty()) Note(stringResource(R.string.empty_period))
        else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.forEachIndexed { index, item -> TopRow(index + 1, item, session) { onClick(index) } }
        }
    }
}

/** A small grey sentence. */
@Composable
fun Note(text: String, modifier: Modifier = Modifier) = Text(text, modifier, Type.footnote, LocalPalette.current.secondary)

/** While nothing is there to show: a wheel, or why nothing comes. */
@Composable
fun Waiting(session: Session, asking: Boolean) {
    val trouble = session.trouble
    if (!asking && trouble != null) Empty(Icons.cloud, stringResource(trouble))
    else Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) { Spinner(30.dp) }
}

/** Over numbers that could not be asked for again: why they are the last ones known. */
@Composable
fun OfflineNote(trouble: Int) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    Symbol(Icons.cloud, 17.dp, LocalPalette.current.secondary)
    Note(stringResource(trouble))
}

/** The whole row answers a touch, and pales a little while it is held. */
@Composable
fun Modifier.tapFade(onClick: () -> Unit): Modifier {
    val touch = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    return pressFade(touch).then(Modifier.tap(touch, onClick))
}

fun share(value: Int, top: Int?): Float = if (top == null || top <= 0) 0f else value.toFloat() / top
