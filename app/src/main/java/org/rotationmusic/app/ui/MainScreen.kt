package org.rotationmusic.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.rotationmusic.app.R
import org.rotationmusic.app.core.Person
import org.rotationmusic.app.core.Session
import org.rotationmusic.app.kit.*

@Composable
fun MainScreen(session: Session) {
    var tab by rememberSaveable { mutableStateOf("overview") }
    val names = listOf(R.string.nav_overview, R.string.nav_history, R.string.nav_wrapped, R.string.nav_friends, R.string.nav_settings).map { stringResource(it) }
    val tabs = remember(session.isDemo, names) {
        listOfNotNull(
            BarTab("overview", names[0], Icons.bars),
            BarTab("history", names[1], Icons.history),
            BarTab("wrapped", names[2], Icons.sparkles),
            // The demo has nobody to be friends with.
            if (session.isDemo) null else BarTab("friends", names[3], Icons.people),
            BarTab("settings", names[4], Icons.gear),
        )
    }
    AskForReminder(session)
    val viewing = session.viewing
    // Friends is about my own connections, so looking at someone else's
    // numbers moves the app to the overview.
    LaunchedEffect(viewing) { if (viewing != null) tab = "overview" }

    Tabs(
        tabs, tab, { tab = it; session.stale() },
        above = if (viewing == null) null else { frost -> ViewingStrip(viewing, frost) { session.viewing = null } },
        aboveHeight = if (viewing == null) 0.dp else 56.dp,
    ) { page ->
        when (page) {
            "overview" -> OverviewScreen(session)
            "history" -> HistoryScreen(session)
            "wrapped" -> WrappedScreen(session)
            "friends" -> FriendsScreen(session)
            else -> SettingsScreen(session)
        }
    }
}

/** Whose numbers these are, and the way back to one's own. */
@Composable
private fun ViewingStrip(person: Person, frost: Frost, back: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        Modifier.fillMaxWidth().height(48.dp).glass(frost, CircleShape).padding(start = 18.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Symbol(Icons.eye, 18.dp, palette.secondary)
        Text(stringResource(R.string.viewing).format(person.name), Modifier.weight(1f), Type.subheadline, maxLines = 1)
        TintedButton(stringResource(R.string.viewing_back), onClick = back)
    }
}
