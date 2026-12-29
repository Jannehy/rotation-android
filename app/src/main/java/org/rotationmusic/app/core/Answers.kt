package org.rotationmusic.app.core

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * What the server has said so far, by what was asked.
 *
 * A page shows the last answer at once and puts the new one in its place when
 * it arrives. The answers also lie on the device, so the numbers of yesterday
 * are there the moment the app opens – and when the server is out of reach.
 */
class Answers(context: Context) {
    private val folder = File(context.cacheDir, "answers")
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val kept = mutableStateMapOf<String, Any>()

    @Suppress("UNCHECKED_CAST")
    operator fun <T : Any> get(key: String): T? = kept[key] as T?

    /** The answer kept on the device, unless there is one in memory already. */
    suspend fun <T : Any> recall(key: String, type: KSerializer<T>) {
        if (kept.containsKey(key)) return
        val old = withContext(Dispatchers.IO) {
            runCatching { json.decodeFromString(type, file(key).readText()) }.getOrNull()
        }
        if (old != null && !kept.containsKey(key)) kept[key] = old
    }

    /** [store] is false for the demo, whose numbers are made anew each time. */
    suspend fun <T : Any> keep(key: String, type: KSerializer<T>, value: T, store: Boolean) {
        if (kept[key] != value) kept[key] = value
        if (!store) return
        withContext(Dispatchers.IO) {
            runCatching {
                folder.mkdirs()
                file(key).writeText(json.encodeToString(type, value))
            }
        }
    }

    fun forget() {
        kept.clear()
        folder.listFiles()?.forEach { it.delete() }
    }

    private fun file(key: String) = File(folder, key.replace(Regex("[^A-Za-z0-9-]"), "_") + ".json")
}
