package com.omb9.glucosehero.data.learn

import androidx.compose.runtime.Immutable
import java.time.LocalDate

/** Top-level groupings for the offline Learn library. [key] matches index.json. */
enum class LearnCategory(val key: String, val label: String) {
    RECIPES("recipes", "Recipes"),
    EXERCISE("exercise", "Exercise"),
    BASICS("basics", "Basics"),
    ;

    companion object {
        fun fromKey(key: String): LearnCategory? =
            entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

@Immutable
data class LearnSource(
    val title: String,
    val url: String,
)

/**
 * One article listed in assets/learn/index.json. [file] is a path relative to
 * assets/learn/. [reviewedOn] is null until the content has been reviewed.
 */
@Immutable
data class LearnArticle(
    val id: String,
    val title: String,
    val category: LearnCategory,
    val tags: List<String>,
    val file: String,
    val sources: List<LearnSource>,
    val reviewedOn: LocalDate?,
)

@Immutable
data class LearnIndex(
    val contentVersion: Int,
    val articles: List<LearnArticle>,
) {
    fun article(id: String): LearnArticle? = articles.firstOrNull { it.id == id }

    companion object {
        val EMPTY = LearnIndex(contentVersion = 0, articles = emptyList())
    }
}
