package org.rotationmusic.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import org.rotationmusic.app.R
import org.rotationmusic.app.core.Format
import org.rotationmusic.app.core.SeasonReminder
import org.rotationmusic.app.core.Session
import org.rotationmusic.app.kit.*

@Composable
fun SettingsScreen(session: Session) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var discoverable by remember(session.me) { mutableStateOf(session.me?.discoverable ?: true) }
    var remind by remember { mutableStateOf(session.settings.seasonReminder) }
    val allow = rememberReminderSwitch(session) { remind = it }

    Page(stringResource(R.string.nav_settings), spacing = 0.dp) {
        if (session.isDemo) item(key = "demo") {
            Group {
                FormRow(icon = Icons.wand) { Text(stringResource(R.string.demo_banner), Modifier.weight(1f), color = LocalPalette.current.accent) }
                FreeRow { Note(stringResource(R.string.demo_explain)) }
                ActionRow(stringResource(R.string.demo_connect)) { session.signOut() }
            }
        } else {
            item(key = "account") {
                Group(stringResource(R.string.card_account)) {
                    ValueRow(stringResource(R.string.settings_user), session.me?.user?.name ?: "–")
                    session.me?.bounds?.takeIf { it.firstPlay > 0 }?.let { bounds ->
                        ValueRow(stringResource(R.string.settings_since), Format.date(bounds.firstPlay))
                        ValueRow(stringResource(R.string.settings_total), Format.number(bounds.historyPlays))
                    }
                    ValueRow(stringResource(R.string.settings_server), session.serverAddress)
                }
            }
            item(key = "discoverable") {
                Group(footer = stringResource(R.string.settings_discoverable_hint)) {
                    SwitchRow(stringResource(R.string.settings_discoverable), discoverable) { value ->
                        discoverable = value
                        scope.launch { if (session.perform { session.source!!.setDiscoverable(value) } == null) discoverable = !value }
                    }
                }
            }
            item(key = "leave") {
                Group {
                    ActionRow(stringResource(R.string.settings_signout), danger = true) { session.signOut() }
                    ActionRow(stringResource(R.string.settings_other_server)) { session.forgetServer() }
                }
            }
        }
        item(key = "colour") {
            Group(stringResource(R.string.settings_colour), stringResource(R.string.settings_colour_hint)) {
                FreeRow {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Wear.entries.forEach { option -> Colour(option, session.accent == option.id) { session.chooseAccent(option.id) } }
                    }
                }
            }
        }
        item(key = "recap") {
            Group(stringResource(R.string.card_season), stringResource(R.string.settings_season_hint)) {
                SwitchRow(stringResource(R.string.settings_season), session.storyAllYear) { session.showStoryAllYear(it) }
                SwitchRow(stringResource(R.string.settings_notify), remind) { value ->
                    remind = value
                    allow(value)
                }
            }
        }
        item(key = "about") {
            Group(stringResource(R.string.card_about), stringResource(R.string.settings_data)) {
                ValueRow("Rotation", session.me?.version?.ifEmpty { null } ?: "–")
                ActionRow("GitHub", Icons.code) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, "https://github.com/Jannehy/rotation".toUri())) }
                }
            }
        }
    }
}

@Composable
private fun Colour(option: Wear, chosen: Boolean, onSelect: () -> Unit) = Box(
    Modifier.semantics { contentDescription = option.id; selected = chosen }.tapFade(onSelect)
        .border(if (chosen) 2.dp else 0.dp, if (chosen) LocalPalette.current.label else Color.Transparent, CircleShape).padding(4.dp)
        .size(34.dp).clip(CircleShape).background(remember(option) { Brush.linearGradient(listOf(option.accent, option.second)) }),
)

/** Turns the yearly reminder on or off; on, it first asks the phone. The switch follows the phone's answer, not the other way round. */
@Composable
private fun rememberReminderSwitch(session: Session, shown: (Boolean) -> Unit): (Boolean) -> Unit {
    val context = LocalContext.current
    fun set(value: Boolean) {
        session.settings.seasonReminder = value
        SeasonReminder.refresh(context)
        shown(value)
    }
    val question = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { set(it) }
    return { value ->
        session.settings.notificationsAsked = true
        if (value && !mayNotify(context)) question.launch(Manifest.permission.POST_NOTIFICATIONS) else set(value)
    }
}

/** The reminder is on by default: asks for it once, after someone has signed in, and arms 1 December. */
@Composable
fun AskForReminder(session: Session) {
    if (session.isDemo) return
    val context = LocalContext.current
    val turn = rememberReminderSwitch(session) { }
    LaunchedEffect(Unit) {
        if (!session.settings.notificationsAsked && session.settings.seasonReminder) turn(true) else SeasonReminder.refresh(context)
    }
}

private fun mayNotify(context: android.content.Context) = Build.VERSION.SDK_INT < 33 ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
