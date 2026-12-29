package org.rotationmusic.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.rotationmusic.app.R
import org.rotationmusic.app.core.Session
import org.rotationmusic.app.kit.*

/** The app's mark: a record, drawn rather than shipped as an image. */
@Composable
fun RecordMark(size: Dp) {
    val dark = LocalPalette.current.dark
    Canvas(Modifier.size(size)) {
        val radius = this.size.minDimension / 2
        // On a black page the record itself is a shade lighter, or it would have no edge.
        drawCircle(if (dark) Color(0xFF1C1C1E) else Color.Black, radius)
        listOf(0.78f, 0.60f, 0.42f).forEach { drawCircle(Color.White, radius * it, alpha = 0.18f, style = Stroke(radius * 0.05f)) }
        drawCircle(Accent, radius * 0.24f)
        drawCircle(Color.Black, radius * 0.07f)
    }
}

/** What both pages have in common: the mark, what is asked for in the middle, a line at the foot. */
@Composable
private fun Welcome(mark: Dp, title: Float, line: String, foot: String, content: @Composable ColumnScope.() -> Unit) {
    val palette = LocalPalette.current
    val focus = LocalFocusManager.current
    BoxWithConstraints(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { focus.clearFocus() } }.safeDrawingPadding()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
            RecordMark(mark)
            Text("Rotation", Modifier.padding(top = 14.dp), Type.rounded(title))
            Text(line, Modifier.padding(top = 4.dp), Type.footnote, palette.secondary, align = TextAlign.Center)
            Column(Modifier.padding(top = 26.dp).widthIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content)
            Spacer(Modifier.weight(1f).heightIn(min = 24.dp))
            Text(foot, Modifier.padding(horizontal = 12.dp).padding(bottom = 22.dp), Type.caption2, palette.tertiary, align = TextAlign.Center)
        }
    }
}

@Composable
private fun Field(content: @Composable () -> Unit) = Box(
    Modifier.fillMaxWidth().height(50.dp).clip(CircleShape).background(LocalPalette.current.card).padding(horizontal = 18.dp), contentAlignment = Alignment.CenterStart,
) { content() }

@Composable
private fun Trouble(session: Session) {
    session.errorRes?.let { Text(stringResource(it), style = Type.caption, color = LocalPalette.current.red, align = TextAlign.Center) }
}

/** First screen: where does your Rotation live – or would you rather look around first? */
@Composable
fun ServerSetupScreen(session: Session) {
    var address by remember { mutableStateOf(session.serverAddress) }
    val focus = LocalFocusManager.current
    val connect = { if (address.isNotBlank()) { focus.clearFocus(); session.connect(address.trim()) } }
    Welcome(76.dp, 34f, stringResource(R.string.setup_tagline), stringResource(R.string.setup_footnote)) {
        Field { TypeField(address, stringResource(R.string.setup_address), { address = it }, Modifier.fillMaxWidth(), type = KeyboardType.Uri, action = ImeAction.Go, onAction = connect) }
        ProminentButton(stringResource(R.string.setup_connect), Modifier.fillMaxWidth(), enabled = address.isNotBlank(), busy = session.isWorking, onClick = connect)
        Trouble(session)
        WordButton(stringResource(R.string.setup_demo), style = Type.subheadline) { session.startDemo() }
    }
}

@Composable
fun LoginScreen(session: Session) {
    var username by remember { mutableStateOf(session.username.orEmpty()) }
    var password by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    val second = remember { FocusRequester() }
    val ready = username.isNotBlank() && password.isNotBlank()
    val signIn = { if (ready) { focus.clearFocus(); session.signIn(username.trim(), password) } }
    Welcome(64.dp, 30f, stringResource(R.string.login_sub), session.serverAddress) {
        Field { TypeField(username, stringResource(R.string.login_user), { username = it }, Modifier.fillMaxWidth(), action = ImeAction.Next, onAction = { second.requestFocus() }) }
        Field { TypeField(password, stringResource(R.string.login_pass), { password = it }, Modifier.fillMaxWidth().focusRequester(second), secret = true, action = ImeAction.Go, onAction = signIn) }
        ProminentButton(stringResource(R.string.login_go), Modifier.fillMaxWidth(), enabled = ready, busy = session.isWorking, onClick = signIn)
        Trouble(session)
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            WordButton(stringResource(R.string.login_other_server), style = Type.footnote) { session.forgetServer() }
            WordButton(stringResource(R.string.setup_demo), style = Type.footnote) { session.startDemo() }
        }
    }
}
