package org.rotationmusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.rotationmusic.app.R
import org.rotationmusic.app.core.*
import org.rotationmusic.app.kit.*

/**
 * What to look at: a track, an artist or an album – and over which period.
 *
 * The period travels with the target so the numbers match the list the name
 * was tapped in. The recap screen passes its year, everything else the period
 * its chips are set to.
 */
data class DetailTarget(val kind: String, val id: String, val range: String)

/**
 * The sheet every name in a list opens. Inside it names keep working, so an
 * artist leads to a track and a track back to its album.
 */
fun Sheets.showDetail(session: Session, target: DetailTarget) = show { close ->
    val pushed = remember { Pushed<DetailTarget>() }
    PushStack(pushed, { DetailPage(target, session, doneButton(close), pushed::push) }) { next, back ->
        DetailPage(next, session, BarButton(Icons.chevronLeft, LocalKitWords.current.back, run = back), pushed::push)
    }
}

@Composable
private fun DetailPage(target: DetailTarget, session: Session, left: BarButton, open: (DetailTarget) -> Unit) {
    val user = session.viewing?.id
    val answer = rememberAnswer(session, "detail-${session.whose}-${target.kind}-${target.range}-${target.id}", ItemDetail.serializer()) {
        it.detail(target.kind, target.id, target.range, user)
    }
    val data = answer.value
    SheetPage(data?.displayName.orEmpty(), left, spacing = 18.dp) {
        when {
            data != null -> body(data, session, open)
            answer.asking -> item { Waiting(session, true) }
            else -> item { Note(stringResource(R.string.detail_missing), Modifier.padding(top = 40.dp)) }
        }
    }
}

private fun LazyListScope.body(data: ItemDetail, session: Session, open: (DetailTarget) -> Unit) {
    val range = data.range.key
    item(key = "header") { Header(data, session) }
    item(key = "tiles") {
        val tiles = mutableListOf(
            Triple(Format.number(data.plays), stringResource(R.string.stat_plays), true),
            Triple(Format.duration(data.seconds), stringResource(R.string.stat_time), false),
        )
        if (data.firstPlay > 0) {
            tiles += Triple(Format.date(data.firstPlay), stringResource(R.string.detail_first), false)
            tiles += Triple(Format.ago(data.lastPlay), stringResource(R.string.detail_last), false)
        }
        if (data.kind == "album" && data.trackTotal > 0) tiles += Triple("${data.tracks}/${data.trackTotal}", stringResource(R.string.detail_heard), false)
        Tiles(tiles)
    }
    if (data.months.isNotEmpty()) item(key = "months") {
        val months = remember(data.months) { padMonths(data.months, 12) }
        Section(stringResource(R.string.detail_months) + " · " + stringResource(R.string.range_all)) {
            Bars(months.map { it.plays }, 70.dp, 3.dp, Accent) { _, plays -> if (plays > 0) 0.85f else 0.2f }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(months.first().month, style = Type.mono.copy(fontSize = Type.tab.fontSize), color = LocalPalette.current.tertiary)
                Text(months.last().month, style = Type.mono.copy(fontSize = Type.tab.fontSize), color = LocalPalette.current.tertiary)
            }
        }
    }
    if (data.hours.any { it > 0 }) item(key = "hours") {
        Section(stringResource(R.string.detail_hours) + " · " + stringResource(R.string.range_all)) {
            Bars(data.hours, 46.dp, 2.dp, AccentAlt, round = 2.dp) { _, plays -> if (plays > 0) 0.85f else 0.25f }
            AxisRow(listOf("0", "6", "12", "18"))
        }
    }
    if (data.topTracks.isNotEmpty()) item(key = "tracks") {
        Section(stringResource(R.string.card_tracks)) {
            data.topTracks.forEachIndexed { i, track ->
                TopRow(i + 1, TopItem(track.title, track.artist, track.art, track.plays, share(track.plays, data.topTracks.first().plays)), session) {
                    open(DetailTarget("track", track.id, range))
                }
            }
        }
    }
    if (data.topAlbums.isNotEmpty()) item(key = "albums") {
        Section(stringResource(R.string.card_albums)) {
            data.topAlbums.forEachIndexed { i, album ->
                TopRow(i + 1, TopItem(album.name, album.artist.orEmpty(), album.art, album.plays, share(album.plays, data.topAlbums.first().plays)), session) {
                    open(DetailTarget("album", album.id, range))
                }
            }
        }
    }
}

/** A card with its name in small capitals. */
@Composable
fun Section(title: String, content: @Composable ColumnScope.() -> Unit) = Card(spacing = 10.dp) {
    Kicker(title)
    content()
}

@Composable
private fun Header(data: ItemDetail, session: Session) {
    val palette = LocalPalette.current
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        // A song can be listened to, not only counted. The badge is always
        // there: on a touch screen nothing reveals itself.
        if (data.kind == "track") PlayableCover(data, session)
        else Artwork(data.art, data.displayName, 84.dp, session, round = data.kind == "artist")
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(data.displayName, style = Type.title3.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 2)
            if (data.subtitle.isNotEmpty()) Text(data.subtitle, style = Type.footnote, color = palette.secondary, maxLines = 2)
            if (data.kind == "artist") Text(
                stringResource(R.string.tracks_count).format(data.tracks) + " · " + stringResource(R.string.albums_count).format(data.albums),
                style = Type.caption, color = palette.secondary,
            )
            Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Badge(periodName(data.range.key), false)
                if (data.rank > 0) Badge("${stringResource(R.string.detail_rank)} ${data.rank}", true)
            }
        }
    }
}

@Composable
private fun PlayableCover(data: ItemDetail, session: Session) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val preview = remember { TrackPreview() }
    var fetching by remember { mutableStateOf(false) }
    DisposableEffect(data.id) { onDispose { preview.stop() } }
    val label = stringResource(R.string.preview_play)
    Box(
        Modifier.semantics { contentDescription = label }.tapFade {
            val api = session.source as? Api
            if (preview.playing) preview.stop()
            else if (api != null && !fetching) scope.launch {
                fetching = true
                preview.play(data.id, Snippet.fetch(context, api, data.id, 0.3))
                fetching = false
            }
        },
        contentAlignment = Alignment.BottomEnd,
    ) {
        Artwork(data.art, data.displayName, 84.dp, session)
        Box(Modifier.offset(5.dp, 5.dp).size(28.dp).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) {
            if (fetching) Spinner(15.dp, OnAccent) else Symbol(if (preview.playing) Icons.pause else Icons.play, 17.dp, OnAccent)
        }
    }
}

/** "30d" -> "30 days". A plain year is already its own label. */
@Composable
private fun periodName(key: String): String = Period.entries.firstOrNull { it.key == key }?.let { stringResource(it.label) } ?: key

@Composable
private fun Badge(text: String, strong: Boolean) {
    val palette = LocalPalette.current
    Text(
        text, Modifier.clip(CircleShape).background(if (strong) palette.accent else palette.fill).padding(horizontal = 10.dp, vertical = 3.dp),
        if (strong) Type.caption.semibold() else Type.caption.medium(), if (strong) palette.onAccent else palette.secondary, maxLines = 1,
    )
}

/**
 * Fills the gaps between the first and last month, then keeps extending
 * backwards – two plays in two months would draw two slabs otherwise.
 */
fun padMonths(months: List<MonthPoint>, minimum: Int): List<MonthPoint> {
    if (months.isEmpty()) return emptyList()
    fun parts(key: String): Pair<Int, Int> {
        val pieces = key.split("-")
        return (pieces.getOrNull(0)?.toIntOrNull() ?: 0) to (pieces.getOrNull(1)?.toIntOrNull() ?: 1)
    }
    fun key(year: Int, month: Int) = "%04d-%02d".format(year, month)

    val counts = months.associate { it.month to it.plays }
    var (year, month) = parts(months.first().month)
    val (endYear, endMonth) = parts(months.last().month)
    val filled = ArrayDeque<MonthPoint>()
    while (year < endYear || (year == endYear && month <= endMonth)) {
        val name = key(year, month)
        filled.add(MonthPoint(name, counts[name] ?: 0))
        month += 1
        if (month > 12) { month = 1; year += 1 }
    }
    var (headYear, headMonth) = parts(months.first().month)
    while (filled.size < minimum) {
        headMonth -= 1
        if (headMonth < 1) { headMonth = 12; headYear -= 1 }
        filled.addFirst(MonthPoint(key(headYear, headMonth), 0))
    }
    return filled
}
