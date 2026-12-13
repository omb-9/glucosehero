package com.omb9.glucosehero.data.learn

import java.time.LocalDate
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnIndexParserTest {

    @Test
    fun `parses content version and every field of a valid article`() {
        val index = LearnIndexParser.parse(
            """
            {
              "contentVersion": 3,
              "articles": [
                {
                  "id": "placeholder-basics",
                  "title": "Placeholder: Basics",
                  "category": "basics",
                  "tags": ["placeholder", "basics"],
                  "file": "placeholder-basics.md",
                  "sources": [{"title": "Example source", "url": "https://example.org/page"}],
                  "reviewedOn": "2026-11-30"
                }
              ]
            }
            """.trimIndent(),
        )

        assertEquals(3, index.contentVersion)
        val article = index.articles.single()
        assertEquals("placeholder-basics", article.id)
        assertEquals("Placeholder: Basics", article.title)
        assertEquals(LearnCategory.BASICS, article.category)
        assertEquals(listOf("placeholder", "basics"), article.tags)
        assertEquals("placeholder-basics.md", article.file)
        assertEquals(listOf(LearnSource("Example source", "https://example.org/page")), article.sources)
        assertEquals(LocalDate.of(2026, 11, 30), article.reviewedOn)
        assertEquals(article, index.article("placeholder-basics"))
    }

    @Test
    fun `null or invalid reviewedOn means not yet reviewed`() {
        val index = LearnIndexParser.parse(
            """
            {"contentVersion": 1, "articles": [
              {"id": "a", "title": "A", "category": "recipes", "file": "a.md", "reviewedOn": null},
              {"id": "b", "title": "B", "category": "recipes", "file": "b.md", "reviewedOn": "soon"},
              {"id": "c", "title": "C", "category": "recipes", "file": "c.md"}
            ]}
            """.trimIndent(),
        )

        assertEquals(3, index.articles.size)
        index.articles.forEach { assertNull(it.reviewedOn) }
    }

    @Test
    fun `missing optional fields default to empty and unknown keys are ignored`() {
        val index = LearnIndexParser.parse(
            """
            {"contentVersion": 2, "extra": true, "articles": [
              {"id": "a", "title": "A", "category": "exercise", "file": "a.md", "author": "x"}
            ]}
            """.trimIndent(),
        )

        val article = index.articles.single()
        assertTrue(article.tags.isEmpty())
        assertTrue(article.sources.isEmpty())
        assertEquals(LearnCategory.EXERCISE, article.category)
    }

    @Test
    fun `category matching ignores case and surrounding spaces`() {
        val index = LearnIndexParser.parse(
            """{"contentVersion": 1, "articles": [
              {"id": "a", "title": "A", "category": " Recipes ", "file": "a.md"}
            ]}""",
        )

        assertEquals(LearnCategory.RECIPES, index.articles.single().category)
    }

    @Test
    fun `drops articles with unknown category, unsafe id, blank title or unsafe file`() {
        val index = LearnIndexParser.parse(
            """
            {"contentVersion": 1, "articles": [
              {"id": "ok", "title": "Ok", "category": "basics", "file": "ok.md"},
              {"id": "cat", "title": "Cat", "category": "news", "file": "cat.md"},
              {"id": "Bad Id", "title": "Bad", "category": "basics", "file": "bad.md"},
              {"id": "slash/id", "title": "Slash", "category": "basics", "file": "slash.md"},
              {"id": "blank", "title": "  ", "category": "basics", "file": "blank.md"},
              {"id": "escape", "title": "Escape", "category": "basics", "file": "../secret.md"},
              {"id": "absolute", "title": "Absolute", "category": "basics", "file": "/data/x.md"},
              {"id": "notmd", "title": "Not md", "category": "basics", "file": "page.html"}
            ]}
            """.trimIndent(),
        )

        assertEquals(listOf("ok"), index.articles.map { it.id })
    }

    @Test
    fun `keeps only the first article for a duplicated id`() {
        val index = LearnIndexParser.parse(
            """
            {"contentVersion": 1, "articles": [
              {"id": "dup", "title": "First", "category": "basics", "file": "first.md"},
              {"id": "dup", "title": "Second", "category": "recipes", "file": "second.md"}
            ]}
            """.trimIndent(),
        )

        assertEquals("First", index.articles.single().title)
    }

    @Test
    fun `drops sources that are not https or have no title, and trims tags`() {
        val index = LearnIndexParser.parse(
            """
            {"contentVersion": 1, "articles": [
              {"id": "a", "title": "A", "category": "basics", "file": "a.md",
               "tags": [" one ", "", "one", "two"],
               "sources": [
                 {"title": "Secure", "url": "https://example.org"},
                 {"title": "Plain", "url": "http://example.org"},
                 {"title": "Script", "url": "javascript:alert(1)"},
                 {"title": "", "url": "https://example.org/untitled"}
               ]}
            ]}
            """.trimIndent(),
        )

        val article = index.articles.single()
        assertEquals(listOf("one", "two"), article.tags)
        assertEquals(listOf("Secure"), article.sources.map { it.title })
    }

    @Test
    fun `nested file paths inside the learn folder are allowed`() {
        assertTrue(LearnIndexParser.isSafeFile("recipes/placeholder.md"))
        assertFalse(LearnIndexParser.isSafeFile("recipes/../placeholder.md"))
        assertFalse(LearnIndexParser.isSafeFile("recipes//placeholder.md"))
        assertFalse(LearnIndexParser.isSafeFile("./placeholder.md"))
    }

    @Test
    fun `empty article list parses to an empty index`() {
        val index = LearnIndexParser.parse("""{"contentVersion": 0, "articles": []}""")

        assertEquals(0, index.contentVersion)
        assertTrue(index.articles.isEmpty())
        assertNull(index.article("anything"))
    }

    @Test(expected = SerializationException::class)
    fun `malformed json throws`() {
        LearnIndexParser.parse("""{"contentVersion": 1, "articles": [""")
    }
}
