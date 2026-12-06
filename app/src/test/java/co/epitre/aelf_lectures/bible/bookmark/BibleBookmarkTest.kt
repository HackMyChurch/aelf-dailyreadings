package co.epitre.aelf_lectures.bible.bookmark

import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmark
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmarkColor
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmarkRepository
import org.json.JSONObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

class BibleBookmarkTest {

    @Test
    fun testSerializationRoundtrip() {
        val original = BibleBookmark(
            id = "test-id-123",
            bookRef = "Gn",
            chapterRef = "1",
            startVerse = 1,
            startOffset = 5,
            endVerse = 3,
            endOffset = 20,
            exact = "Au commencement, Dieu créa le ciel et la terre.",
            prefix = "Text before ",
            suffix = " text after",
            colorKey = "blue",
            title = "Mon passage préféré",
            note = "À relire avant la liturgie.",
            createdAt = 1000000L,
            updatedAt = 2000000L
        )

        val jsonString = original.toJsonString()
        val restored = BibleBookmark.fromJsonString(jsonString)

        assertEquals(original.id, restored.id)
        assertEquals(original.bookRef, restored.bookRef)
        assertEquals(original.chapterRef, restored.chapterRef)
        assertEquals(original.startVerse, restored.startVerse)
        assertEquals(original.startOffset, restored.startOffset)
        assertEquals(original.endVerse, restored.endVerse)
        assertEquals(original.endOffset, restored.endOffset)
        assertEquals(original.exact, restored.exact)
        assertEquals(original.prefix, restored.prefix)
        assertEquals(original.suffix, restored.suffix)
        assertEquals(original.colorKey, restored.colorKey)
        assertEquals(original.title, restored.title)
        assertEquals(original.note, restored.note)
        assertEquals(original.createdAt, restored.createdAt)
        assertEquals(original.updatedAt, restored.updatedAt)
    }

    @Test
    fun testCustomizationDefaults() {
        // New fields should default to: yellow color, empty title, empty note.
        val bookmark = BibleBookmark(
            bookRef = "Ps",
            chapterRef = "23",
            startVerse = 1,
            startOffset = 0,
            endVerse = 1,
            endOffset = 10,
            exact = "Le Seigneur est mon berger"
        )

        assertEquals(BibleBookmarkColor.DEFAULT.key, bookmark.colorKey)
        assertEquals("", bookmark.title)
        assertEquals("", bookmark.note)
        assertEquals(BibleBookmarkColor.YELLOW, BibleBookmarkColor.fromKey(bookmark.colorKey))
    }

    @Test
    fun testColorKeyFallbackWhenMissingOrUnknown() {
        // Missing colorKey -> default (yellow).
        val noColor = BibleBookmark.fromJsonString(
            """
            {
              "id": "b1",
              "bookRef": "Ex",
              "chapterRef": "3",
              "range": { "startVerse": 1, "startOffset": 0, "endVerse": 1, "endOffset": 5 },
              "textQuote": { "exact": "Le buisson", "prefix": "", "suffix": "" }
            }
        """.trimIndent()
        )
        assertEquals(BibleBookmarkColor.DEFAULT.key, noColor.colorKey)

        // Unknown colorKey -> default (yellow).
        assertEquals(BibleBookmarkColor.DEFAULT, BibleBookmarkColor.fromKey("neon"))
        assertEquals(BibleBookmarkColor.DEFAULT, BibleBookmarkColor.fromKey(null))
        assertEquals(BibleBookmarkColor.DEFAULT, BibleBookmarkColor.fromKey(""))

        // Known key, case-insensitive.
        assertEquals(BibleBookmarkColor.BLUE, BibleBookmarkColor.fromKey("blue"))
        assertEquals(BibleBookmarkColor.BLUE, BibleBookmarkColor.fromKey("Blue"))
    }

    @Test
    fun testJsNestedFormatDeserialization() {
        val jsJsonString = """
            {
              "id": "bookmark-456",
              "bookRef": "Ex",
              "chapterRef": "3",
              "range": {
                "startVerse": 2,
                "startOffset": 10,
                "endVerse": 4,
                "endOffset": 15
              },
              "textQuote": {
                "exact": "Le buisson était enflammé",
                "prefix": "et voici ",
                "suffix": " mais ne se consumait pas"
              }
            }
        """.trimIndent()

        val bookmark = BibleBookmark.fromJsonString(jsJsonString)

        assertEquals("bookmark-456", bookmark.id)
        assertEquals("Ex", bookmark.bookRef)
        assertEquals("3", bookmark.chapterRef)
        assertEquals(2, bookmark.startVerse)
        assertEquals(10, bookmark.startOffset)
        assertEquals(4, bookmark.endVerse)
        assertEquals(15, bookmark.endOffset)
        assertEquals("Le buisson était enflammé", bookmark.exact)
        assertEquals("et voici ", bookmark.prefix)
        assertEquals(" mais ne se consumait pas", bookmark.suffix)
    }

    @Test
    fun testJsNestedFormatDeserializationWithCreatedAt() {
        val jsJsonString = """
            {
              "id": "bookmark-456",
              "bookRef": "Ex",
              "chapterRef": "3",
              "createdAt": 1700000000000,
              "range": {
                "startVerse": 2,
                "startOffset": 10,
                "endVerse": 4,
                "endOffset": 15
              },
              "textQuote": {
                "exact": "Le buisson était enflammé",
                "prefix": "et voici ",
                "suffix": " mais ne se consumait pas"
              }
            }
        """.trimIndent()

        val bookmark = BibleBookmark.fromJsonString(jsJsonString)

        assertEquals("bookmark-456", bookmark.id)
        assertEquals(1700000000000L, bookmark.createdAt)
    }

    @Test
    fun testDefaultValuesWhenMissing() {
        val json = JSONObject().apply {
            put("bookRef", "Ps")
            put("chapterRef", "23")
            put("exact", "Le Seigneur est mon berger")
        }

        val bookmark = BibleBookmark.fromJsonObject(json)

        assertNotNull(bookmark.id)
        assertEquals("Ps", bookmark.bookRef)
        assertEquals("23", bookmark.chapterRef)
        assertEquals("Le Seigneur est mon berger", bookmark.exact)
    }

    @Test
    fun testBibleOrderComparator() {
        val bmGenesis1 = BibleBookmark(
            bookRef = "Gn", chapterRef = "1", startVerse = 1, startOffset = 0,
            endVerse = 2, endOffset = 10, exact = "Genesis 1:1"
        )
        val bmGenesis1Later = BibleBookmark(
            bookRef = "Gn", chapterRef = "1", startVerse = 1, startOffset = 15,
            endVerse = 2, endOffset = 10, exact = "Genesis 1:1 later"
        )
        val bmExodus = BibleBookmark(
            bookRef = "Ex", chapterRef = "1", startVerse = 1, startOffset = 0,
            endVerse = 1, endOffset = 5, exact = "Exodus 1:1"
        )
        val bmMatthew = BibleBookmark(
            bookRef = "Mt", chapterRef = "1", startVerse = 1, startOffset = 0,
            endVerse = 1, endOffset = 5, exact = "Matthew 1:1"
        )
        val bmRevelation = BibleBookmark(
            bookRef = "Ap", chapterRef = "22", startVerse = 21, startOffset = 0,
            endVerse = 22, endOffset = 10, exact = "Revelation 22:21"
        )

        val list = listOf(bmRevelation, bmExodus, bmGenesis1Later, bmMatthew, bmGenesis1)
        val sorted = list.sortedWith(BibleBookmarkRepository.BIBLE_ORDER_COMPARATOR)

        assertEquals(bmGenesis1, sorted[0])
        assertEquals(bmGenesis1Later, sorted[1])
        assertEquals(bmExodus, sorted[2])
        assertEquals(bmMatthew, sorted[3])
        assertEquals(bmRevelation, sorted[4])
    }

    @Test
    fun testEsther3SubVerseBookmarkOrdering() {
        // In Esther chapter 3, verse 13 is split across 13, 13a, 13b... 13g.
        // Both bookmarks keep startVerse = 13, but have cumulative offsets.
        val bmEsther13b = BibleBookmark(
            bookRef = "Est", chapterRef = "3", startVerse = 13, startOffset = 350,
            endVerse = 13, endOffset = 450, exact = "Sub-verse 13b text"
        )
        val bmEsther13d = BibleBookmark(
            bookRef = "Est", chapterRef = "3", startVerse = 13, startOffset = 700,
            endVerse = 13, endOffset = 800, exact = "Sub-verse 13d text"
        )

        val list = listOf(bmEsther13d, bmEsther13b)
        val sorted = list.sortedWith(BibleBookmarkRepository.BIBLE_ORDER_COMPARATOR)

        assertEquals(bmEsther13b, sorted[0])
        assertEquals(bmEsther13d, sorted[1])
    }

    @Test
    fun testPrologueAndVerse0BookmarkSerializationAndOrdering() {
        // Ben Sira Prologue (Chapter 0, Verse 0) and Cantique des Cantiques preliminary text (Verse 0)
        val bmBenSiraPrologue = BibleBookmark(
            bookRef = "Si", chapterRef = "0", startVerse = 0, startOffset = 0,
            endVerse = 0, endOffset = 50, exact = "LA LOI, les Prophètes..."
        )
        val bmCantiqueElle = BibleBookmark(
            bookRef = "Ct", chapterRef = "2", startVerse = 0, startOffset = 0,
            endVerse = 0, endOffset = 4, exact = "ELLE"
        )
        val bmCantiqueVerse1 = BibleBookmark(
            bookRef = "Ct", chapterRef = "2", startVerse = 1, startOffset = 0,
            endVerse = 1, endOffset = 20, exact = "Je suis la rose..."
        )

        val jsonString = bmBenSiraPrologue.toJsonString()
        val restored = BibleBookmark.fromJsonString(jsonString)

        assertEquals("Si", restored.bookRef)
        assertEquals("0", restored.chapterRef)
        assertEquals(0, restored.startVerse)
        assertEquals(0, restored.startOffset)

        val list = listOf(bmCantiqueVerse1, bmCantiqueElle, bmBenSiraPrologue)
        val sorted = list.sortedWith(BibleBookmarkRepository.BIBLE_ORDER_COMPARATOR)

        assertEquals(bmCantiqueElle, sorted[0])
        assertEquals(bmCantiqueVerse1, sorted[1])
        assertEquals(bmBenSiraPrologue, sorted[2])
    }
}
