package org.rotationmusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.rotationmusic.app.R
import org.rotationmusic.app.core.*
import org.rotationmusic.app.kit.*
import java.util.Locale

@Composable
fun OverviewScreen(session: Session) {
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    val viewing = session.viewing
    val answer = rememberAnswer(session, "overview-${session.whose}-${period.key}", Overview.serializer()) { it.overview(period, viewing?.id) }
    val canManage = !session.isDemo && viewing == null
    val managed = if (!canManage) null
    else rememberAnswer(session, "playlists", ManagedPlaylists.serializer()) { ManagedPlaylists(it.playlists()) }
    val sheets = LocalSheets.current
    val plays = stringResource(R.string.plays_count)
    val list = playlistAction(session, period, managed)

    Page(viewing?.name ?: stringResource(R.string.nav_overview), refresh = answer.again) {
        // Once a year the recap announces itself here.
        session.me?.season?.takeIf { it.open }?.let { season -> item(key = "season") { SeasonBanner(session, season.year) } }
        item(key = "periods") { PeriodChips(period) { period = it } }

        val data = answer.value
        if (data == null) {
            item(key = "waiting") { Waiting(session, answer.asking) }
            return@Page
        }
        session.trouble?.let { item(key = "offline") { OfflineNote(it) } }
        item(key = "tiles") {
            Tiles(listOf(
                Triple(Format.number(data.summary.plays), stringResource(R.string.stat_plays), true),
                Triple(Format.duration(data.summary.seconds), stringResource(R.string.stat_time), false),
                Triple(Format.number(data.summary.artists), stringResource(R.string.stat_artists), false),
                Triple(Format.number(data.summary.tracks), stringResource(R.string.stat_tracks), false),
                Triple(Format.number(data.summary.activeDays), stringResource(R.string.stat_active), false),
                Triple("${data.streaks.current}", stringResource(R.string.stat_streak), false),
            ))
        }
        item(key = "timeline") { RotationCard(stringResource(R.string.card_timeline)) { TimelineChart(data.timeline) { plays.format(it) } } }
        item(key = "clock") { RotationCard(stringResource(R.string.card_clock)) { RecordClock(data.clock) { plays.format(it) } } }
        item(key = "artists") {
            val tracks = stringResource(R.string.tracks_count)
            val top = data.artists.take(10)
            TopCard(
                stringResource(R.string.card_artists), session,
                top.map { TopItem(it.name, tracks.format(it.tracks), it.art, it.plays, share(it.plays, top.first().plays), round = true) },
            ) { sheets.showDetail(session, DetailTarget("artist", top[it].id, period.key)) }
        }
        item(key = "tracks") {
            val top = data.tracks.take(10)
            TopCard(
                stringResource(R.string.card_tracks), session,
                top.map { TopItem(it.title, it.artist, it.art, it.plays, share(it.plays, top.first().plays)) }, list,
            ) { sheets.showDetail(session, DetailTarget("track", top[it].id, period.key)) }
        }
        item(key = "albums") {
            val top = data.albums.take(10)
            TopCard(
                stringResource(R.string.card_albums), session,
                top.map { TopItem(it.name, it.artist.orEmpty(), it.art, it.plays, share(it.plays, top.first().plays)) },
            ) { sheets.showDetail(session, DetailTarget("album", top[it].id, period.key)) }
        }
        if (data.genres.isNotEmpty()) item(key = "genres") {
            RotationCard(stringResource(R.string.card_genres)) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    data.genres.forEach { GenreRow(it, share(it.plays, data.genres.first().plays)) }
                }
            }
        }
        if (data.discoveries.isNotEmpty()) item(key = "discoveries") {
            RotationCard(stringResource(R.string.card_discoveries)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    data.discoveries.forEach { found ->
                        Row(
                            Modifier.clip(CircleShape).background(LocalPalette.current.fill)
                                .clickable { sheets.showDetail(session, DetailTarget("artist", found.id, period.key)) }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(found.name, style = Type.footnote, maxLines = 1)
                            Text("${found.plays}", style = Type.caption2.digits(), color = LocalPalette.current.tertiary)
                        }
                    }
                }
            }
        }
    }
}

/**
 * The button over the top tracks: it says what it will do, and offers a way
 * out once Rotation is looking after a list.
 */
@Composable
private fun playlistAction(session: Session, period: Period, managed: Answer<ManagedPlaylists>?): CardAction? {
    if (managed == null) return null
    val scope = rememberCoroutineScope()
    val overlay = LocalOverlay.current
    var writing by remember { mutableStateOf(false) }
    val existing = managed.value?.playlists?.firstOrNull { it.range == period.key }
    val done = stringResource(R.string.playlist_done)
    val dropped = stringResource(R.string.playlist_dropped)
    val failed = stringResource(R.string.playlist_failed)
    return CardAction(
        stringResource(if (existing == null) R.string.playlist_make else R.string.playlist_update), writing,
        if (existing == null) null else stringResource(R.string.playlist_drop),
        onRun = {
            scope.launch {
                writing = true
                val written = session.perform { session.source!!.writePlaylist(period.key, Locale.getDefault().language) }
                managed.again()
                writing = false
                overlay.ask(written?.let { done.format(it.playlist.name, it.tracks) } ?: failed, null, Answer("OK", strong = true))
            }
        },
        onSecondary = {
            scope.launch {
                val gone = session.perform { session.source!!.dropPlaylist(period.key) } != null
                managed.again()
                overlay.ask(if (gone) dropped else failed, null, Answer("OK", strong = true))
            }
        },
    )
}

/** The card that brings the recap forward once a year. */
@Composable
private fun SeasonBanner(session: Session, year: Int) {
    val scope = rememberCoroutineScope()
    val sheets = LocalSheets.current
    val overlay = LocalOverlay.current
    val failed = stringResource(session.trouble ?: R.string.error_generic)
    var loading by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Brush.linearGradient(listOf(Accent, Deep, AccentAlt))).padding(18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.season_title).format(year), style = Type.title3.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold), color = Color.White)
            Text(stringResource(R.string.season_sub), style = Type.footnote, color = Color.White.copy(alpha = 0.85f))
        }
        // The year is fetched before the story opens, so its first card is never an empty screen.
        ProminentButton(stringResource(R.string.season_open), icon = Icons.play, busy = loading, fill = Color.White, on = Color.Black, small = true) {
            scope.launch {
                loading = true
                val recap = session.perform { session.source!!.wrapped(year, null) }
                loading = false
                if (recap != null) sheets.showStory(session, recap) else overlay.ask(failed, null, Answer("OK", strong = true))
            }
        }
    }
}

@Composable
private fun GenreRow(genre: GenreEntry, share: Float) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(genre.name, Modifier.width(96.dp), Type.footnote, maxLines = 1)
        Bar(share.coerceAtLeast(0.02f), Modifier.weight(1f), 8.dp)
        Text(Format.number(genre.plays), Modifier.width(40.dp), Type.caption.digits(), LocalPalette.current.secondary, align = TextAlign.End, maxLines = 1)
    }
}
