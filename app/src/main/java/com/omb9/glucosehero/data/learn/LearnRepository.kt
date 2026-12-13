package com.omb9.glucosehero.data.learn

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException

/**
 * Reads the bundled, offline Learn library from assets/learn/. Nothing here
 * touches the network. The parsed index is cached for the process lifetime
 * because assets cannot change while the app is running.
 */
@Singleton
class LearnRepository @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val mutex = Mutex()
    private var cachedIndex: LearnIndex? = null

    /** The parsed index, or [LearnIndex.EMPTY] if the bundled file is missing or malformed. */
    suspend fun index(): LearnIndex = mutex.withLock {
        cachedIndex ?: withContext(Dispatchers.IO) { readIndex() }.also { cachedIndex = it }
    }

    /** Markdown body for [article], or null if the asset cannot be read. */
    suspend fun articleText(article: LearnArticle): String? = withContext(Dispatchers.IO) {
        try {
            context.assets.open("$ASSET_DIR/${article.file}").bufferedReader().use { it.readText() }
        } catch (e: IOException) {
            Log.w(TAG, "Learn article ${article.id} could not be read", e)
            null
        }
    }

    private fun readIndex(): LearnIndex = try {
        val text = context.assets.open(INDEX_FILE).bufferedReader().use { it.readText() }
        LearnIndexParser.parse(text)
    } catch (e: IOException) {
        Log.w(TAG, "Learn index could not be read", e)
        LearnIndex.EMPTY
    } catch (e: SerializationException) {
        Log.w(TAG, "Learn index is malformed", e)
        LearnIndex.EMPTY
    } catch (e: IllegalArgumentException) {
        Log.w(TAG, "Learn index is malformed", e)
        LearnIndex.EMPTY
    }

    private companion object {
        const val TAG = "LearnRepository"
        const val ASSET_DIR = "learn"
        const val INDEX_FILE = "$ASSET_DIR/index.json"
    }
}
