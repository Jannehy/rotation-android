package org.rotationmusic.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.rotationmusic.app.R
import org.rotationmusic.app.core.*
import org.rotationmusic.app.kit.*

@Composable
fun FriendsScreen(session: Session) {
    val answer = rememberAnswer(session, "friends", FriendLists.serializer()) { it.friends() }
    val scope = rememberCoroutineScope()
    val overlay = LocalOverlay.current
    val sheets = LocalSheets.current
    /** Whose button was just touched: it turns until the lists have changed. */
    var busy by remember { mutableStateOf<String?>(null) }
    val requested = stringResource(R.string.friends_requested)
    val now = stringResource(R.string.friends_now)
    val failed = stringResource(R.string.error_generic)

    fun change(person: Person, work: suspend (Source) -> String?) {
        if (busy != null) return
        busy = person.id
        scope.launch {
            val word = session.perform { work(session.source!!) ?: "" }
            answer.again()
            busy = null
            if (word == null) overlay.say(failed, Icons.error) else if (word.isNotEmpty()) overlay.say(word, Icons.people)
        }
    }
    fun add(person: Person) = change(person) { if (it.addFriend(person.id)) now else requested }
    fun remove(person: Person, withdraw: Boolean) = change(person) { it.removeFriend(person.id, withdraw); null }

    val incoming = stringResource(R.string.friends_incoming)
    val yours = stringResource(R.string.friends_yours)
    val outgoing = stringResource(R.string.friends_outgoing)
    val suggestions = stringResource(R.string.friends_suggestions)
    val nobody = stringResource(R.string.friends_none)
    val nobodyElse = stringResource(R.string.friends_nosuggestions)

    Page(stringResource(R.string.nav_friends), refresh = answer.again, spacing = 8.dp) {
        item(key = "hint") { Note(stringResource(R.string.friends_hint)) }
        val lists = answer.value
        if (lists == null) {
            item(key = "waiting") { Waiting(session, answer.asking) }
            return@Page
        }
        if (lists.incoming.isNotEmpty()) people(incoming, lists.incoming) { person ->
            TintedButton(stringResource(R.string.friends_accept), busy = busy == person.id) { add(person) }
        }
        people(yours, lists.friends, nobody) { person ->
            val anchor = rememberAnchor()
            val view = stringResource(R.string.friends_view)
            val compare = stringResource(R.string.friends_compare)
            val gone = stringResource(R.string.friends_remove)
            if (busy == person.id) Box(Modifier.size(40.dp), Alignment.Center) { Spinner() }
            else IconButton(Icons.more, stringResource(R.string.friends_more), Modifier.anchor(anchor)) {
                overlay.menu(
                    anchor,
                    listOf(
                        MenuItem(view, Icons.eye) { session.viewing = person },
                        MenuItem(compare, Icons.bars) { sheets.show { close -> CompareSheet(session, person, close) } },
                    ),
                    listOf(MenuItem(gone, Icons.personRemove, danger = true) { remove(person, false) }),
                )
            }
        }
        if (lists.outgoing.isNotEmpty()) people(outgoing, lists.outgoing) { person ->
            TintedButton(stringResource(R.string.friends_withdraw), busy = busy == person.id) { remove(person, true) }
        }
        people(suggestions, lists.suggestions, nobodyElse) { person ->
            TintedButton(stringResource(R.string.friends_add), busy = busy == person.id) { add(person) }
        }
    }
}

private fun LazyListScope.people(title: String, people: List<Person>, empty: String? = null, trailing: @Composable (Person) -> Unit) {
    item(key = title) { Kicker(title, Modifier.padding(top = 10.dp)) }
    if (people.isEmpty() && empty != null) item(key = "$title.empty") { Text(empty, style = Type.footnote, color = LocalPalette.current.tertiary) }
    items(people, key = { "$title.${it.id}" }) { person ->
        Row(
            Modifier.animateItem().fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(LocalPalette.current.card).heightIn(min = 58.dp).padding(start = 12.dp, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(34.dp).clip(CircleShape).background(Accent), contentAlignment = Alignment.Center) {
                Text(person.name.take(1).uppercase(), style = Type.subheadline.semibold(), color = OnAccent)
            }
            Text(person.name, Modifier.weight(1f), Type.subheadline, maxLines = 1)
            trailing(person)
        }
    }
}

/** Two people side by side, over a period of its own. */
@Composable
private fun CompareSheet(session: Session, friend: Person, close: () -> Unit) {
    var period by remember { mutableStateOf(Period.MONTH) }
    val answer = rememberAnswer(session, "compare-${friend.id}-${period.key}", Comparison.serializer()) { it.compare(friend.id, period) }
    SheetPage(friend.name, doneButton(close), spacing = 16.dp) {
        item(key = "periods") { PeriodChips(period) { period = it } }
        val data = answer.value
        if (data == null) {
            item(key = "waiting") { Waiting(session, answer.asking) }
            return@SheetPage
        }
        item(key = "sides") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Side(data.me, Accent, Modifier.weight(1f))
                Text("vs", Modifier.padding(top = 34.dp), Type.caption, LocalPalette.current.tertiary)
                Side(data.them, AccentAlt, Modifier.weight(1f))
            }
        }
        if (data.shared.isEmpty()) item(key = "none") { Note(stringResource(R.string.empty_overlap)) }
        else item(key = "shared") {
            RotationCard(stringResource(R.string.card_shared)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Legend(data.me.user.name, Accent)
                    Legend(data.them.user.name, AccentAlt)
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { data.shared.forEach { SharedRow(it) } }
            }
        }
    }
}

@Composable
private fun SharedRow(entry: SharedArtist) {
    val mine = Accent
    val theirs = AccentAlt
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(entry.name, Modifier.width(96.dp), Type.footnote, maxLines = 1)
        Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).drawBehind {
            drawRect(theirs)
            drawRect(mine, size = Size(size.width * entry.mine / (entry.mine + entry.theirs).coerceAtLeast(1), size.height))
        })
        Text("${entry.mine} · ${entry.theirs}", Modifier.width(60.dp), Type.caption2.digits(), LocalPalette.current.secondary, maxLines = 1, align = TextAlign.End)
    }
}

@Composable
private fun Side(side: ComparisonSide, colour: Color, modifier: Modifier) {
    val palette = LocalPalette.current
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(palette.card).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(side.user.name, style = Type.subheadline.semibold(), maxLines = 1)
        Text(Format.number(side.summary.plays), style = Type.rounded(32f, 38f), color = colour, maxLines = 1)
        Kicker(stringResource(R.string.stat_plays))
        Text(Format.duration(side.summary.seconds), style = Type.caption, color = palette.secondary, maxLines = 1)
        Text(stringResource(R.string.artists_count).format(side.summary.artists), style = Type.caption, color = palette.secondary, maxLines = 1)
    }
}

@Composable
private fun Legend(name: String, colour: Color) = Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(8.dp).clip(CircleShape).background(colour))
    Text(name, style = Type.caption2, color = LocalPalette.current.secondary, maxLines = 1)
}
