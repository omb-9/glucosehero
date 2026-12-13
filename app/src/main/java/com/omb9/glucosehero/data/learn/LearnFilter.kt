package com.omb9.glucosehero.data.learn

import java.util.Locale

/**
 * Category and text filtering for the Learn list. Pure so it can be unit tested.
 *
 * The query is split on whitespace and every word has to appear (case
 * insensitive, as a substring) in the title or in at least one tag. A leading
 * "#" on a word is ignored so "#breakfast" matches the tag "breakfast". A
 * blank query matches everything, and a null [category] means all categories.
 */
object LearnFilter {

    fun filter(
        articles: List<LearnArticle>,
        category: LearnCategory?,
        query: String,
    ): List<LearnArticle> {
        val terms = queryTerms(query)
        return articles.filter { article ->
            (category == null || article.category == category) && matches(article, terms)
        }
    }

    internal fun queryTerms(query: String): List<String> =
        query.trim()
            .split(Regex("\\s+"))
            .map { it.trimStart('#').lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }

    private fun matches(article: LearnArticle, terms: List<String>): Boolean {
        if (terms.isEmpty()) return true
        val title = article.title.lowercase(Locale.ROOT)
        val tags = article.tags.map { it.lowercase(Locale.ROOT) }
        return terms.all { term -> title.contains(term) || tags.any { it.contains(term) } }
    }
}
