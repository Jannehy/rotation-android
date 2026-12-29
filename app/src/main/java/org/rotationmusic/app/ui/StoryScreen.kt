package org.rotationmusic.app.ui

import android.content.Context
import android.media.MediaPlayer
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.lifecycle.compose.LifecycleResumeEffect
import org.rotationmusic.app.R
import org.rotationmusic.app.core.Api
import org.rotationmusic.app.core.Session
import org.rotationmusic.app.core.Snippet
import org.rotationmusic.app.core.Wrapped
import org.rotationmusic.app.kit.*
import kotlin.math.PI
import kotlin.math.sin

private const val HOLD_MS = 7_000f
private const val QUESTION_MS = 14_000f
private const val ANSWERED_MS = 1_600f
private const val TAP_MS = 220L
private const val COOLDOWN_MS = 500L

fun Sheets.showStory(session: Session, data: Wrapped) = show(whole = true) { close -> StoryScreen(data, session, close) }

/**
 * The year as a story: full screen, one card at a time, running by itself.
 *
 * Hold to pause, tap left or right to step. Two cards ask before they tell,
 * because a number lands differently when you have just guessed at it. Four
 * of the cards bring a song with them; the others let it run on.
 */
@Composable
private fun StoryScreen(data: Wrapped, session: Session, onClose: () -> Unit) {
    val context = LocalContext.current
    val cards = remember(data) { storyCards(data) }
    var index by remember { mutableIntStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    /** The app is not in front: neither time nor music goes on. */
    var away by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(session.settings.storyMuted) }
    val answers = remember { mutableStateMapOf<Int, Boolean>() }
    var confetti by remember { mutableIntStateOf(0) }
    val shake = remember { Animatable(0f) }
    var lastStep by remember { mutableLongStateOf(0L) }
    // Read only where the bars are drawn: sixty times a second is too often to compose.
    val progress = remember { mutableFloatStateOf(0f) }
    val player = remember { StoryPlayer() }
    var closed by remember { mutableStateOf(false) }

    fun leave() { if (!closed) { closed = true; onClose() } }
    fun step(direction: Int, byItself: Boolean = false) {
        val now = System.currentTimeMillis()
        // Two taps that close together are one thumb, not a wish to skip two.
        if (!byItself && now - lastStep < COOLDOWN_MS) return
        lastStep = now
        val next = index + direction
        if (next >= cards.size) leave() else index = next.coerceAtLeast(0)
    }

    DisposableEffect(Unit) { onDispose { player.stop() } }
    LifecycleResumeEffect(Unit) {
        away = false
        player.resume()
        onPauseOrDispose { away = true; player.pause() }
    }

    LaunchedEffect(index) {
        val api = session.source as? Api ?: return@LaunchedEffect
        val track = cards[index].music ?: return@LaunchedEffect
        player.play(track.id, Snippet.fetch(context, api, track.id), muted)
    }

    // Counts only while it runs, so a pause of any length leaves the card exactly where it was.
    LaunchedEffect(index) {
        progress.floatValue = 0f
        val card = cards[index]
        if (card.isFinale) { progress.floatValue = 1f; return@LaunchedEffect }
        var span = if (card.isQuestion) QUESTION_MS else HOLD_MS
        var elapsed = 0f
        var last = withFrameMillis { it }
        while (elapsed < span) {
            val now = withFrameMillis { it }
            val passed = (now - last).coerceAtMost(100)
            last = now
            if (paused || away) continue
            // An answer shortens what is left: enough to see the confetti.
            if (card.isQuestion && answers[index] != null && span > ANSWERED_MS) span = minOf(span, elapsed + ANSWERED_MS)
            elapsed += passed
            progress.floatValue = (elapsed / span).coerceAtMost(1f)
        }
        step(1, byItself = true)
    }

    // The flinch of a wrong answer.
    LaunchedEffect(answers[index]) {
        if (answers[index] == false) {
            shake.snapTo(0f)
            shake.animateTo(1f, tween(500, easing = LinearEasing))
            shake.snapTo(0f)
        }
    }

    KitTheme(Accent, OnAccent, dark = true) {
        SystemBars(dark = true)
        val accent = Accent
        val second = AccentAlt
        Box(
            Modifier.fillMaxSize()
                .drawBehind {
                    drawRect(Color(0xFF07070C))
                    val top = Offset(size.width / 2, 0f)
                    val foot = Offset(0f, size.height)
                    drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.35f), accent.copy(alpha = 0f)), top, 620.dp.toPx()))
                    drawRect(Brush.radialGradient(listOf(second.copy(alpha = 0.30f), second.copy(alpha = 0f)), foot, 560.dp.toPx()))
                }
                // The page steps and pauses from behind the card, so a button on a question keeps its own tap.
                .pointerInput(cards) {
                    detectTapGestures(
                        onPress = { offset ->
                            val down = System.currentTimeMillis()
                            val released = tryAwaitRelease()
                            paused = false
                            if (!released || System.currentTimeMillis() - down >= TAP_MS) return@detectTapGestures
                            if (offset.x < size.width * 0.33f) step(-1)
                            // A question and the last card wait for a decision, so tapping onwards is off there.
                            else if (!cards[index].wantsTouches) step(1)
                        },
                        onLongPress = { paused = true },
                    )
                },
        ) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Canvas(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 10.dp).height(3.dp)) {
                    val gap = 4.dp.toPx()
                    val w = (size.width - gap * (cards.size - 1)) / cards.size
                    val round = CornerRadius(size.height / 2)
                    for (i in cards.indices) {
                        val x = i * (w + gap)
                        drawRoundRect(Color.White, Offset(x, 0f), Size(w, size.height), round, alpha = 0.22f)
                        val part = if (i < index) 1f else if (i > index) 0f else progress.floatValue
                        if (part > 0f) drawRoundRect(Color.White, Offset(x, 0f), Size((w * part).coerceAtLeast(size.height), size.height), round)
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
                    StoryIcon(if (muted) Icons.speakerOff else Icons.speaker, stringResource(R.string.story_sound)) {
                        muted = !muted
                        session.settings.storyMuted = muted
                        player.setMuted(muted)
                    }
                    StoryIcon(Icons.close, stringResource(R.string.story_close), ::leave)
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    AnimatedContent(
                        index, transitionSpec = { (fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 12 }).togetherWith(fadeOut(tween(180))) }, label = "card",
                    ) { position ->
                        Box(
                            Modifier.fillMaxWidth().padding(horizontal = 22.dp).graphicsLayer {
                                translationX = 9.dp.toPx() * sin(shake.value * PI * 4).toFloat()
                                alpha = if (paused) 0.55f else 1f
                            },
                            contentAlignment = Alignment.Center,
                        ) {
                            cards[position].content(StoryContext(
                                data = data, answered = answers[position],
                                answer = { right ->
                                    if (answers[position] == null) {
                                        answers[position] = right
                                        if (right) confetti += 1
                                        buzz(context, right)
                                    }
                                },
                                skip = { step(1) }, close = ::leave, session = session,
                                scoreLine = answers.values.let { given ->
                                    if (given.isEmpty()) null else stringResource(R.string.story_score).format(given.count { it }, given.size)
                                },
                            ))
                        }
                    }
                }
            }
            if (confetti > 0) key(confetti) { Confetti() }
        }
    }
}

@Composable
private fun StoryIcon(icon: ImageVector, label: String, onClick: () -> Unit) = Box(
    Modifier.semantics { contentDescription = label }.tapFade(onClick).size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)),
    contentAlignment = Alignment.Center,
) { Symbol(icon, 21.dp, Color.White) }

private fun buzz(context: Context, success: Boolean) {
    runCatching {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else @Suppress("DEPRECATION") (context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator)
        vibrator?.vibrate(VibrationEffect.createWaveform(if (success) longArrayOf(0, 12, 40, 12) else longArrayOf(0, 160), -1))
    }
}

/** Plays the songs behind the story, fading between them. */
class StoryPlayer {
    private var player: MediaPlayer? = null
    private var current: String? = null
    private var ready = false

    /** [file] already holds the middle of the song – see [Snippet]. */
    fun play(id: String, file: java.io.File?, muted: Boolean) {
        if (file == null || id == current) return
        stop()
        current = id
        runCatching {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { media ->
                    ready = true
                    media.setVolume(0f, 0f)
                    media.isLooping = true
                    media.start()
                    if (!muted) fade(media, 0.55f)
                }
                prepareAsync()
            }
        }
    }

    fun setMuted(muted: Boolean) {
        val media = player ?: return
        if (muted) media.setVolume(0f, 0f) else fade(media, 0.55f)
    }

    fun pause() { if (ready) runCatching { player?.pause() } }
    fun resume() { if (ready) runCatching { player?.start() } }

    fun stop() {
        runCatching { player?.release() }
        player = null
        current = null
        ready = false
    }

    private fun fade(media: MediaPlayer, target: Float) {
        Thread {
            var level = 0f
            while (level < target && media === player) {
                level += target / 30f
                runCatching { media.setVolume(level, level) }
                Thread.sleep(45)
            }
        }.start()
    }
}
