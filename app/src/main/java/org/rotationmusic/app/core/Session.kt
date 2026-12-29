package org.rotationmusic.app.core

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.rotationmusic.app.R

/** Who is signed in, against which server – and whether this is the demo. */
class Session(context: Context) : ViewModel() {

    enum class Stage { LOADING, SERVER, LOGIN, READY }

    private val app = context.applicationContext
    private val prefs = Prefs(app)

    var stage by mutableStateOf(Stage.LOADING)
        private set
    var source by mutableStateOf<Source?>(null)
        private set
    var me by mutableStateOf<MeInfo?>(null)
        private set
    var viewing by mutableStateOf<Person?>(null)
    var errorRes by mutableStateOf<Int?>(null)
    var isWorking by mutableStateOf(false)
        private set

    /**
     * The recap playlists written during this run, by year.
     *
     * The same button sits on the last story card and at the foot of the
     * recap. Pressing it in one place has to settle the other, and the recap
     * is not fetched again when the story closes – so the answer lives here
     * rather than in either screen.
     */
    val wrappedPlaylists = mutableStateMapOf<Int, WrappedPlaylist>()

    /** What the pages show, kept over tabs, periods and starts. */
    val answers = Answers(app)

    /** Why the last request came to nothing, or null when it did not. */
    var trouble by mutableStateOf<Int?>(null)
        private set

    /** Goes up when what is on screen should be asked for again. */
    var round by mutableIntStateOf(0)
        private set
    private var roundAt = System.currentTimeMillis()

    /** Back in the app or on another page: ask again, but not every few seconds. */
    fun stale() {
        val now = System.currentTimeMillis()
        if (now - roundAt < 60_000) return
        roundAt = now
        round += 1
    }

    /** One sign-in at a time, however many requests found the session gone. */
    private val door = Mutex()
    private var opened = 0

    val scope: CoroutineScope get() = viewModelScope
    val isDemo: Boolean get() = source?.isDemo == true
    val settings: Prefs get() = prefs

    /** The palette, observable – so a change repaints without a restart. */
    var accent by mutableStateOf(prefs.accent)
        private set

    /** Whether the recap page offers its story outside the season, observable as well. */
    var storyAllYear by mutableStateOf(prefs.storyAllYear)
        private set

    fun showStoryAllYear(value: Boolean) {
        prefs.storyAllYear = value
        storyAllYear = value
    }

    fun chooseAccent(id: String) {
        prefs.accent = id
        prefs.icon = id
        accent = id
    }
    val serverAddress: String get() = prefs.serverAddress
    val username: String? get() = prefs.username
    private val api: Api? get() = source as? Api
    /** The connection that carries the session, for artwork. */
    val http get() = api?.http

    init {
        restore()
    }

    private fun restore() {
        val address = prefs.serverAddress
        val url = if (address.isBlank()) null else Api.normalize(address)
        if (url == null) {
            stage = Stage.SERVER
            return
        }
        val client = Api(url)
        source = client
        val user = prefs.username
        if (user == null) {
            stage = Stage.LOGIN
            return
        }
        scope.launch {
            // Whoever was signed in sees their numbers at once; the server is
            // asked meanwhile and says so if it no longer knows them.
            answers.recall(ME, MeInfo.serializer())
            answers.get<MeInfo>(ME)?.let {
                me = it
                stage = Stage.READY
            }
            val fresh = perform { client.me() }
            when {
                fresh != null -> {
                    me = fresh
                    stage = Stage.READY
                    answers.keep(ME, MeInfo.serializer(), fresh, store = true)
                }
                stage == Stage.LOADING -> stage = Stage.LOGIN
            }
        }
    }

    fun connect(address: String, onDone: (Boolean) -> Unit = {}) {
        val url = Api.normalize(address)
        if (url == null) {
            errorRes = R.string.error_address
            onDone(false)
            return
        }
        isWorking = true
        val client = Api(url)
        scope.launch {
            try {
                client.probe()
                prefs.serverAddress = url.toString()
                source = client
                errorRes = null
                stage = Stage.LOGIN
                onDone(true)
            } catch (e: SourceException) {
                errorRes = e.messageRes()
                onDone(false)
            } finally {
                isWorking = false
            }
        }
    }

    fun signIn(username: String, password: String) {
        val client = api ?: return
        isWorking = true
        scope.launch {
            try {
                client.login(username, password)
                val person = client.me()
                withContext(Dispatchers.IO) {
                    answers.forget()
                    prefs.savePassword(username, password)
                }
                me = person
                prefs.username = username
                answers.keep(ME, MeInfo.serializer(), person, store = true)
                errorRes = null
                stage = Stage.READY
            } catch (e: SourceException) {
                errorRes = e.messageRes()
            } finally {
                isWorking = false
            }
        }
    }

    fun startDemo() {
        if (isWorking) return
        isWorking = true
        scope.launch {
            val demo = withContext(Dispatchers.IO) { DemoSource.load(app) }
            isWorking = false
            if (demo == null) {
                errorRes = R.string.error_generic
                return@launch
            }
            answers.forget()
            source = demo
            errorRes = null
            me = demo.me()
            stage = Stage.READY
        }
    }

    fun signOut() {
        viewing = null
        val client = api
        val rest = prefs.clearCredentials()
        scope.launch {
            withContext(Dispatchers.IO) { rest() }
            client?.logout()
        }
        answers.forget()
        me = null
        if (isDemo) {
            val url = if (prefs.serverAddress.isBlank()) null else Api.normalize(prefs.serverAddress)
            source = url?.let { Api(it) }
            stage = if (url == null) Stage.SERVER else Stage.LOGIN
        } else {
            stage = Stage.LOGIN
        }
    }

    fun forgetServer() {
        prefs.serverAddress = ""
        val rest = prefs.clearCredentials()
        scope.launch(Dispatchers.IO) { rest() }
        answers.forget()
        source = null
        me = null
        viewing = null
        stage = Stage.SERVER
    }

    /** Runs a request and turns an expired session into a silent re-sign-in. */
    suspend fun <T> perform(work: suspend () -> T): T? {
        val before = opened
        return try {
            run(work).also { trouble = null }
        } catch (e: SourceException.Unauthorized) {
            if (signInAgain(before)) {
                runCatching { run(work) }.getOrNull().also { trouble = if (it == null) R.string.error_generic else null }
            } else null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: SourceException) {
            trouble = e.messageRes()
            null
        } catch (e: Exception) {
            trouble = R.string.error_generic
            null
        }
    }

    /** The demo counts its numbers itself, which the main thread has no time for. */
    private suspend fun <T> run(work: suspend () -> T): T =
        if (isDemo) withContext(Dispatchers.Default) { work() } else work()

    /** The server forgets everyone on a restart: in again with the stored password. */
    private suspend fun signInAgain(before: Int): Boolean = door.withLock {
        // Somebody else has just done it.
        if (opened != before) return@withLock true
        val client = api ?: return@withLock false
        val user = prefs.username
        val password = user?.let { withContext(Dispatchers.IO) { prefs.password(it) } }
        if (user == null || password == null) {
            stage = Stage.LOGIN
            return@withLock false
        }
        try {
            client.login(user, password)
            opened += 1
            true
        } catch (e: SourceException.Unauthorized) {
            stage = Stage.LOGIN
            false
        } catch (e: SourceException) {
            trouble = e.messageRes()
            false
        }
    }

    private companion object {
        const val ME = "me"
    }
}
