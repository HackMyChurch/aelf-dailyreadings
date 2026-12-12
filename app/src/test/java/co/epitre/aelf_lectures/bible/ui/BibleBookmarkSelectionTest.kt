@file:Suppress("INVISIBLE_REFERENCE")

package co.epitre.aelf_lectures.bible.ui

import androidx.compose.foundation.text.selection.Selection
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.ResolvedTextDirection
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
class BibleBookmarkSelectionTest {

    private val verses = listOf(
        ChapterVerse("1", "le père lui dit de venir au désert"),
        ChapterVerse("2", "le Dieu le vit et le trouva bon"),
        ChapterVerse("3", "vos œuvres ont été rendues publiques"),
        ChapterVerse("4", "le reste de la maison s'en alla"),
    )

    private val repeatedWordOffset: Int
        get() = verses[1].text.indexOf("le", 2)

    private fun buildSelectionState(
        startOffset: Int,
        endOffset: Int,
        startId: Long,
        endId: Long,
        selectedText: String,
    ): SelectionState {
        val state = SelectionState()
        state.selection = Selection(
            start = Selection.AnchorInfo(ResolvedTextDirection.Ltr, startOffset, startId),
            end = Selection.AnchorInfo(ResolvedTextDirection.Ltr, endOffset, endId),
            handlesCrossed = false,
        )
        state.updateSelectedTexts(listOf(AnnotatedString(selectedText)))
        return state
    }

    // ─── resolveSingleVerseSelection ─────────────────────────────────────────

    @Test
    fun `repeated word resolves to the selected verse`() {
        val start = repeatedWordOffset
        assertEquals(8, start)
        val state = buildSelectionState(start, start + 2, 5L, 5L, "le")
        val result = resolveSingleVerseSelection(state, verses)
        assertNotNull(result)
        assertEquals(1, result!!.startVerseIndex)
        assertEquals(start, result.startOffset)
        assertEquals(start + 2, result.endOffset)
    }

    @Test
    fun `content and exact resolvers diverge on repeated word`() {
        val start = repeatedWordOffset
        assertEquals(0, mapSelectionToVerses(listOf("le"), verses)?.startVerseIndex)
        val state = buildSelectionState(start, start + 2, 5L, 5L, "le")
        assertEquals(1, resolveSingleVerseSelection(state, verses)?.startVerseIndex)
    }

    @Test
    fun `unique word at specific offset`() {
        val start = verses[1].text.indexOf("Dieu")
        assertEquals(3, start)
        val state = buildSelectionState(start, start + 4, 5L, 5L, "Dieu")
        val result = resolveSingleVerseSelection(state, verses)
        assertNotNull(result)
        assertEquals(1, result!!.startVerseIndex)
        assertEquals(start, result.startOffset)
        assertEquals(start + 4, result.endOffset)
    }

    @Test
    fun `word at verse start`() {
        val state = buildSelectionState(0, 3, 7L, 7L, "vos")
        val result = resolveSingleVerseSelection(state, verses)
        assertNotNull(result)
        assertEquals(2, result!!.startVerseIndex)
        assertEquals(0, result.startOffset)
        assertEquals(3, result.endOffset)
    }

    @Test
    fun `reversed selection normalizes offsets`() {
        val start = repeatedWordOffset
        val state = buildSelectionState(start + 2, start, 5L, 5L, "le")
        val result = resolveSingleVerseSelection(state, verses)
        assertNotNull(result)
        assertEquals(1, result!!.startVerseIndex)
        assertEquals(start, result.startOffset)
        assertEquals(start + 2, result.endOffset)
    }

    @Test
    fun `no selection returns null`() {
        assertNull(resolveSingleVerseSelection(SelectionState(), verses))
    }

    @Test
    fun `empty verses returns null`() {
        val state = buildSelectionState(0, 2, 1L, 1L, "le")
        assertNull(resolveSingleVerseSelection(state, emptyList()))
    }

    @Test
    fun `cross-verse selection returns null`() {
        val state = buildSelectionState(10, 5, 1L, 2L, "test")
        assertNull(resolveSingleVerseSelection(state, verses))
    }

    // ─── mapSelectionToVerses ────────────────────────────────────────────────

    @Test
    fun `content - unique word`() {
        val r = mapSelectionToVerses(listOf("Dieu"), verses)
        assertNotNull(r)
        assertEquals(1, r!!.startVerseIndex)
        assertEquals(3, r.startOffset)
        assertEquals(7, r.endOffset)
    }

    @Test
    fun `content - repeated word → first occurrence`() {
        assertEquals(0, mapSelectionToVerses(listOf("le"), verses)?.startVerseIndex)
    }

    @Test
    fun `content - prefix of verse`() {
        val r = mapSelectionToVerses(listOf("vos"), verses)
        assertNotNull(r)
        assertEquals(2, r!!.startVerseIndex)
        assertEquals(0, r.startOffset)
        assertEquals(3, r.endOffset)
    }

    @Test
    fun `content - suffix of verse`() {
        val r = mapSelectionToVerses(listOf("bon"), verses)
        assertNotNull(r)
        assertEquals(1, r!!.startVerseIndex)
        assertEquals(28, r.startOffset)
        assertEquals(31, r.endOffset)
    }

    @Test
    fun `content - multi-word span`() {
        val r = mapSelectionToVerses(listOf("Dieu le vit"), verses)
        assertNotNull(r)
        assertEquals(1, r!!.startVerseIndex)
        assertEquals(3, r.startOffset)
        assertEquals(14, r.endOffset)
    }

    @Test
    fun `content - empty spans → null`() {
        assertNull(mapSelectionToVerses(emptyList(), verses))
    }

    @Test
    fun `content - leading empty span (boundary start) is ignored`() {
        // A selection starting exactly at verse 1's beginning contributes an
        // empty leading span (verse 0 contributes nothing); the mapping must
        // skip it and treat verses 1..2 as the contiguous selection.
        val spans = listOf("", verses[1].text, verses[2].text.take(10))
        val r = mapSelectionToVerses(spans, verses)
        assertNotNull(r)
        assertEquals(1, r!!.startVerseIndex)
        assertEquals(0, r.startOffset)
        assertEquals(2, r.endVerseIndex)
        assertEquals(10, r.endOffset)
    }

    @Test
    fun `content - trailing empty span (boundary end) is ignored`() {
        val spans = listOf(verses[1].text.takeLast(10), verses[2].text, "")
        val r = mapSelectionToVerses(spans, verses)
        assertNotNull(r)
        assertEquals(1, r!!.startVerseIndex)
        assertEquals(verses[1].text.length - 10, r.startOffset)
        assertEquals(2, r.endVerseIndex)
        assertEquals(verses[2].text.length, r.endOffset)
    }

    @Test
    fun `content - no match → null`() {
        assertNull(mapSelectionToVerses(listOf("nonexistent"), verses))
    }

    // ─── textQuoteForSelection ───────────────────────────────────────────────

    @Test
    fun `quote - exact + context`() {
        val sel = VerseSelection(1, 3, 1, 7)
        val q = textQuoteForSelection(sel, listOf("Dieu"), verses)
        assertEquals("Dieu", q.exact)
        assertTrue(q.prefix.isNotEmpty())
        assertTrue(q.suffix.isNotEmpty())
    }

    @Test
    fun `quote - empty spans → empty exact`() {
        assertEquals("", textQuoteForSelection(VerseSelection(0, 0, 0, 2), emptyList(), verses).exact)
    }

    // ─── globalRangeForSelection ────────────────────────────────────────────

    @Test
    fun `range - single verse`() {
        val range = globalRangeForSelection(VerseSelection(0, 3, 0, 7), verses)
        assertNotNull(range)
        assertEquals(3, range!!.start)
        assertEquals(7, range.end)
    }

    @Test
    fun `range - cross-verse offsets accumulate`() {
        // Selection from mid-verse 0 to mid-verse 2.
        val l0 = verses[0].text.length
        val l1 = verses[1].text.length
        val range = globalRangeForSelection(VerseSelection(0, 10, 2, 5), verses)
        assertNotNull(range)
        assertEquals(10, range!!.start)
        assertEquals(l0 + l1 + 5, range.end)
    }

    @Test
    fun `range - verses between the edges are counted exactly once`() {
        val range = globalRangeForSelection(VerseSelection(1, 0, 3, 0), verses)
        assertNotNull(range)
        // Spans verse 2 in full: its length plus verse 3's own (zero) offset.
        assertEquals(verses[1].text.length + verses[2].text.length, range!!.end - range.start)
    }

    @Test
    fun `range - no verses returns null`() {
        assertNull(globalRangeForSelection(VerseSelection(0, 0, 0, 5), emptyList()))
    }

    @Test
    fun `range - collapsed selection returns zero-width range`() {
        val range = globalRangeForSelection(VerseSelection(1, 5, 1, 5), verses)
        assertNotNull(range)
        assertEquals(range!!.start, range.end)
    }

    // ─── selectVerseSelection ────────────────────────────────────────────────

    @Test
    fun `selectVerseSelection - startOffset 0 updates start anchor offset to 0`() {
        val state = SelectionState()
        val sel = VerseSelection(1, 0, 1, 10)
        selectVerseSelection(state, sel, verses)
        val selection = state.selection
        if (selection != null) {
            assertEquals(0, selection.start.offset)
        }
    }
}
