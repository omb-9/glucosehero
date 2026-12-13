package com.omb9.glucosehero.data.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnFilterTest {

    private val recipes = article("r1", "Placeholder: Recipes", LearnCategory.RECIPES, listOf("placeholder", "breakfast"))
    private val exercise = article("e1", "Placeholder: Exercise", LearnCategory.EXERCISE, listOf("placeholder", "walking"))
    private val basics = article("b1", "Getting Started", LearnCategory.BASICS, listOf("intro"))
    private val all = listOf(recipes, exercise, basics)

    @Test
    fun `no category and blank query returns everything in order`() {
        assertEquals(all, LearnFilter.filter(all, category = null, query = ""))
        assertEquals(all, LearnFilter.filter(all, category = null, query = "   "))
    }

    @Test
    fun `category filter keeps only that category`() {
        assertEquals(listOf(exercise), LearnFilter.filter(all, LearnCategory.EXERCISE, ""))
        assertEquals(listOf(basics), LearnFilter.filter(all, LearnCategory.BASICS, ""))
    }

    @Test
    fun `query matches title case insensitively`() {
        assertEquals(listOf(basics), LearnFilter.filter(all, null, "getting"))
        assertEquals(listOf(basics), LearnFilter.filter(all, null, "STARTED"))
    }

    @Test
    fun `query matches tags and ignores a leading hash`() {
        assertEquals(listOf(recipes), LearnFilter.filter(all, null, "breakfast"))
        assertEquals(listOf(recipes), LearnFilter.filter(all, null, "#breakfast"))
        assertEquals(listOf(exercise), LearnFilter.filter(all, null, "walk"))
    }

    @Test
    fun `every word must match title or tags`() {
        assertEquals(listOf(recipes), LearnFilter.filter(all, null, "placeholder breakfast"))
        assertTrue(LearnFilter.filter(all, null, "placeholder intro").isEmpty())
    }

    @Test
    fun `category and query combine`() {
        assertEquals(listOf(exercise), LearnFilter.filter(all, LearnCategory.EXERCISE, "placeholder"))
        assertTrue(LearnFilter.filter(all, LearnCategory.BASICS, "placeholder").isEmpty())
    }

    @Test
    fun `query terms are trimmed, lowercased and split on whitespace`() {
        assertEquals(listOf("a", "b"), LearnFilter.queryTerms("  A \t #B  "))
        assertTrue(LearnFilter.queryTerms(" # ").isEmpty())
    }

    @Test
    fun `category keys round trip and unknown keys are null`() {
        LearnCategory.entries.forEach { assertEquals(it, LearnCategory.fromKey(it.key)) }
        assertEquals(null, LearnCategory.fromKey("news"))
    }

    private fun article(
        id: String,
        title: String,
        category: LearnCategory,
        tags: List<String>,
    ) = LearnArticle(
        id = id,
        title = title,
        category = category,
        tags = tags,
        file = "$id.md",
        sources = emptyList(),
        reviewedOn = null,
    )
}
