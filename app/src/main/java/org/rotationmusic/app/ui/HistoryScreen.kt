package org.rotationmusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.rotationmusic.app.R
import org.rotationmusic.app.core.*
import org.rotationmusic.app.kit.*

@Composable
fun HistoryScreen(session: Session) {
    val user = session.viewing?.id
    val whole = rememberAnswer(session, "overview-${session.whose}-${Period.ALL.key}", Overview.serializer()) { it.overview(Period.ALL, user) }
    val recent = rememberAnswer(session, "recent-${session.whose}", RecentPlays.serializer()) { it.recent(60, user) }
    val sheets = LocalSheets.current

    // The rows of the last card are items of their own, so that only the ones on screen exist.
    Page(stringResource(R.string.nav_history), refresh = { recent.again(); whole.again() }, spacing = 0.dp) {
        val data = whole.value
        val plays = recent.value?.plays
        if (data != null || plays != null) session.trouble?.let { item(key = "offline") { Box(Modifier.padding(bottom = 14.dp)) { OfflineNote(it) } } }
        if (data != null) {
            item(key = "heatmap") { RotationCard(stringResource(R.string.card_heatmap), Modifier.padding(bottom = 14.dp)) { Heatmap(data.clock.matrix) } }
            item(key = "streaks") {
                Row(Modifier.padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile("${data.streaks.current}", stringResource(R.string.stat_current), true, Modifier.weight(1f))
                    StatTile("${data.streaks.longest}", stringResource(R.string.stat_longest), false, Modifier.weight(1f))
                }
            }
        }
        if (plays == null) {
            if (data == null) item(key = "waiting") { Waiting(session, recent.asking) }
            return@Page
        }
        item(key = "recent") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)).background(LocalPalette.current.card).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 5.dp)) {
                Text(stringResource(R.string.card_recent), style = Type.subheadline.semibold())
                if (plays.isEmpty()) Note(stringResource(R.string.empty_period), Modifier.padding(top = 12.dp))
            }
        }
        itemsIndexed(plays, key = { i, play -> "${play.playedAt}-${play.id}-$i" }, contentType = { _, _ -> "play" }) { i, play ->
            // The history is the whole story, so the page behind a play shows all of it too.
            PlayRow(play, session, i > 0) { sheets.showDetail(session, DetailTarget("track", play.id, Period.ALL.key)) }
        }
        item(key = "end") { Box(Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp)).background(LocalPalette.current.card)) }
    }
}

@Composable
private fun PlayRow(play: PlayEntry, session: Session, line: Boolean, onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().background(palette.card).padding(horizontal = 16.dp)
            .drawBehind { if (line) drawRect(palette.separator, Offset.Zero, Size(size.width, 0.5.dp.toPx())) }
            .tapFade(onClick).padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Artwork(play.art, play.artist, 42.dp, session)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(play.title, style = Type.subheadline, maxLines = 1)
            Text(play.artist, style = Type.caption, color = palette.secondary, maxLines = 1)
        }
        Text(Format.ago(play.playedAt), style = Type.caption2.digits(), color = palette.tertiary, maxLines = 1)
    }
}
