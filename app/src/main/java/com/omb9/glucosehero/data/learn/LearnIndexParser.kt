package com.omb9.glucosehero.data.learn

import java.time.LocalDate
import java.time.format.DateTimeParseException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Parses assets/learn/index.json into a [LearnIndex].
 *
 * Pure Kotlin with no Android dependencies so it can be unit tested from a
 * JSON string. Entries that cannot be shown safely are dropped rather than
 * failing the whole library: an unknown category, a blank title, an id that
 * would not survive a navigation route, a file path that escapes the learn
 * folder, or a duplicate id. Sources with a non-https URL are dropped too, so
 * the reader only ever opens web links in the browser.
 */
object LearnIndexParser {

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val idPattern = Regex("^[a-z0-9][a-z0-9_-]*$")
    private val filePattern = Regex("^[A-Za-z0-9][A-Za-z0-9_./-]*\\.md$")

    /** Throws [kotlinx.serialization.SerializationException] when the JSON itself is malformed. */
    fun parse(text: String): LearnIndex {
        val raw = json.decodeFromString(RawIndex.serializer(), text)
        val seen = mutableSetOf<String>()
        val articles = raw.articles.mapNotNull { entry ->
            entry.toArticle()?.takeIf { seen.add(it.id) }
        }
        return LearnIndex(contentVersion = raw.contentVersion, articles = articles)
    }

    internal fun isSafeId(id: String): Boolean = idPattern.matches(id)

    internal fun isSafeFile(file: String): Boolean =
        filePattern.matches(file) && file.split('/').none { it == ".." || it == "." || it.isEmpty() }

    internal fun isWebUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > "https://".length
    }

    internal fun parseReviewedOn(value: String?): LocalDate? {
        if (value.isNullOrBlank()) return null
        return try {
            LocalDate.parse(value.trim())
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private fun RawArticle.toArticle(): LearnArticle? {
        val cleanId = id.trim()
        val cleanTitle = title.trim()
        val cleanFile = file.trim()
        val parsedCategory = LearnCategory.fromKey(category) ?: return null
        if (!isSafeId(cleanId) || cleanTitle.isEmpty() || !isSafeFile(cleanFile)) return null
        return LearnArticle(
            id = cleanId,
            title = cleanTitle,
            category = parsedCategory,
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct(),
            file = cleanFile,
            sources = sources
                .filter { it.title.isNotBlank() && isWebUrl(it.url) }
                .map { LearnSource(title = it.title.trim(), url = it.url.trim()) },
            reviewedOn = parseReviewedOn(reviewedOn),
        )
    }

    @Serializable
    private data class RawIndex(
        val contentVersion: Int = 0,
        val articles: List<RawArticle> = emptyList(),
    )

    @Serializable
    private data class RawArticle(
        val id: String = "",
        val title: String = "",
        val category: String = "",
        val tags: List<String> = emptyList(),
        val file: String = "",
        val sources: List<RawSource> = emptyList(),
        val reviewedOn: String? = null,
    )

    @Serializable
    private data class RawSource(
        val title: String = "",
        val url: String = "",
    )
}
