@file:Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")

package co.epitre.aelf_lectures.bible.ui

import androidx.compose.foundation.text.selection.Selection
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.ResolvedTextDirection
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmark

/**
 * Pure helpers that turn a Compose text selection into the fields a
 * [co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmark] needs — the
 * ported equivalent of the legacy WebView `saveCurrentSelection()` in
 * `assets/js/bookmarks.js`.
 *
 * ## How the selection is recovered
 *
 * Compose's `SelectionState` exposes the selection only as
 * `selectedTexts: List<AnnotatedString>` — one entry per *intersected* text
 * item (here, one per verse), in layout order, whitespace preserved, with the
 * character offsets stripped (they are internal-only in Compose 1.13.0).
 *
 * For a **single-verse** selection the list has one element: the selected
 * substring of that verse.
 *
 * For a **multi-verse** selection the list has one element per touched verse:
 * - the FIRST element is a *suffix* of the start verse (from the drag start to
 *   the end of that verse), and
 * - the LAST element is a *prefix* of the end verse (from the start of that
 *   verse to the drag end), with the middle verses (if any) being full.
 *
 * We therefore locate the start verse by a suffix match (offset =
 * `verse.length - span.length`) and the end verse by a prefix match (offset =
 * `span.length`), which avoids the ambiguity of a plain `contains` search and
 * yields the correct character offsets.
 */

/** A selection expressed in chapter-local coordinates (verse index + char offset). */
data class VerseSelection(
    /** Index into the verse list of the verse where the selection starts. */
    val startVerseIndex: Int,
    /** Clean character offset within [startVerseIndex] where the selection starts. */
    val startOffset: Int,
    /** Index into the verse list of the verse where the selection ends. */
    val endVerseIndex: Int,
    /** Clean character offset within [endVerseIndex] where the selection ends. */
    val endOffset: Int,
)

/**
 * The verse number of a verse, for bookmark storage.
 *
 * An empty / non-digit ref maps to 0, matching the WebView, which renders such
 * a verse with `id="verse-0"` (BibleBookChapter.getContent defaults the
 * effective verse id to "0" when the ref is blank). This is how prelude / intro
 * chapters (e.g. the Sirach introduction, chapter "0", whose single verse has
 * no ref) are bookmarked: `startVerse = parseInt("0") = 0`.
 */
fun verseNumberOf(verse: ChapterVerse): Int =
    verse.ref.takeWhile { it.isDigit() }.toIntOrNull() ?: 0

/**
 * Resolves a **single-verse** selection to its exact verse index and character
 * offsets using the precise intra-verse anchors from [SelectionState.selection].
 *
 * `SelectionState.selectedTexts` returns only the intersected *text* with
 * offsets stripped, so a single-word selection of a word that recurs across
 * the chapter ("le", "de", "vos") is ambiguous. The [SelectionState.selection]
 * (internal `Selection`) carries each edge's `offset` — a character offset
 * *within the verse* — pinning the verse unambiguously.
 *
 * Only invoked when both edges lie in the same selectable verse
 * (`start.selectableId == end.selectableId`); cross-verse selections are
 * deferred to [mapSelectionToVerses] (content-matching, unambiguous there).
 *
 * @param state the [SelectionState] currently holding the selection.
 * @param verses the full chapter verses.
 * @return the mapped selection, or `null` if nothing is selected, the selection
 *   crosses verses, or the span cannot be located.
 */
@Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
fun resolveSingleVerseSelection(
    state: SelectionState,
    verses: List<ChapterVerse>,
): VerseSelection? {
    if (verses.isEmpty() || state.selectedTexts.isEmpty()) return null
    val sel = state.selection ?: return null
    if (sel.start.selectableId != sel.end.selectableId) return null
    val lo = minOf(sel.start.offset, sel.end.offset)
    val hi = maxOf(sel.start.offset, sel.end.offset)
    if (lo >= hi) return null

    val span = state.selectedTexts.first().text
    verses.forEachIndexed { index, verse ->
        val text = verse.text
        if (hi <= text.length && text.substring(lo, hi) == span) {
            return VerseSelection(index, lo, index, hi)
        }
    }
    val idx = verses.indexOfFirst { hi <= it.text.length }
    return if (idx >= 0) VerseSelection(idx, lo, idx, hi) else null
}

/**
 * Maps the selected sub-spans (plain text, in document order, as produced by
 * `SelectionState.selectedTexts`) to chapter-local verse indices + character
 * offsets.
 *
 * @param selectedSpans the selected sub-spans (plain text), in document order.
 * @param verses the full chapter verses (source of truth for matching).
 * @return the mapped selection, or `null` if nothing was selected or no verse
 *   matched a span.
 */
fun mapSelectionToVerses(
    selectedSpans: List<String>,
    verses: List<ChapterVerse>,
): VerseSelection? {
    if (selectedSpans.isEmpty() || verses.isEmpty()) return null

    // ── Single-verse selection: one span, a substring of its verse ─────────
    if (selectedSpans.size == 1) {
        val span = selectedSpans.first()
        if (span.isBlank()) return null
        // Whole-verse selection → exact full-verse match (cleanest, unambiguous).
        val exact = verses.indexOfFirst { it.text == span }
        if (exact >= 0) return VerseSelection(exact, 0, exact, verses[exact].text.length)
        val idx = verses.indexOfFirst { it.text.contains(span) }
        if (idx < 0) return null
        val startOffset = verses[idx].text.indexOf(span)
        if (startOffset < 0) return null
        return VerseSelection(idx, startOffset, idx, startOffset + span.length)
    }

    // ── Multi-verse (contiguous) selection ─────────────────────────────────
    // Drop empty spans first: a selection starting exactly at a verse boundary
    // (offset 0) yields a leading empty span (the previous verse contributes
    // nothing), and one ending exactly at a boundary yields a trailing empty
    // span. Empty spans carry no position information and would otherwise
    // break the consecutive-verse arithmetic below.
    val spans = selectedSpans.filter { it.isNotBlank() }
    if (spans.isEmpty()) return null
    val n = spans.size

    // The touched verses are consecutive: span[0] is a suffix of the start
    // verse, span[n-1] a prefix of the end verse, middle spans equal full
    // verses, and endVerse = startVerse + (n - 1).
    val firstSpan = spans.first().trimEnd()
    val lastSpan = spans.last().trimStart()
    if (firstSpan.isEmpty() || lastSpan.isEmpty()) return null

    // Primary pass: the start verse ENDS with the first span (selection began
    // inside it, or exactly at its start).
    for (startVerse in verses.indices) {
        val sv = verses[startVerse].text
        if (!sv.endsWith(firstSpan)) continue
        if (!middleSpansValidate(spans, verses, startVerse)) continue
        val endVerse = startVerse + (n - 1)
        if (endVerse >= verses.size) continue
        if (verses[endVerse].text.startsWith(lastSpan)) {
            return VerseSelection(startVerse, sv.length - firstSpan.length, endVerse, lastSpan.length)
        }
    }
    // Fallback pass: the first span is merely contained (e.g. not a clean suffix).
    for (startVerse in verses.indices) {
        val sv = verses[startVerse].text
        if (!sv.contains(firstSpan)) continue
        if (!middleSpansValidate(spans, verses, startVerse)) continue
        val endVerse = startVerse + (n - 1)
        if (endVerse >= verses.size) continue
        if (verses[endVerse].text.startsWith(lastSpan)) {
            val startOffset = sv.indexOf(firstSpan)
            if (startOffset >= 0) {
                return VerseSelection(startVerse, startOffset, endVerse, lastSpan.length)
            }
        }
    }
    return null
}

/**
 * True if the middle spans (indices 1..n-2) equal the corresponding consecutive
 * full verses after [startVerse]. For n <= 2 there are no middle spans, so this
 * is trivially true. This validation pins the start verse and disambiguates
 * repeated text (the middle full-verse matches are unique in position).
 */
private fun middleSpansValidate(
    selectedSpans: List<String>,
    verses: List<ChapterVerse>,
    startVerse: Int,
): Boolean {
    for (k in 1 until (selectedSpans.size - 1)) {
        val j = startVerse + k
        if (j >= verses.size || verses[j].text != selectedSpans[k].trim()) return false
    }
    return true
}

/** The three text-quote fields stored on a bookmark. */
data class BibleBookmarkTextQuote(
    val exact: String,
    val prefix: String,
    val suffix: String,
)

/**
 * Builds the bookmark's `exact` / `prefix` / `suffix` triple, mirroring
 * `getCleanTextForRange()` + `getCleanTextBefore()/After()` in
 * `assets/js/bookmarks.js` (30-char context, with a separating space).
 */
fun textQuoteForSelection(
    selection: VerseSelection,
    selectedSpans: List<String>,
    verses: List<ChapterVerse>,
): BibleBookmarkTextQuote {
    // Drop empty spans (a selection starting / ending exactly on a verse
    // boundary contributes an empty span) so `exact` stays clean.
    val exact = selectedSpans.filter { it.isNotBlank() }.joinToString(" ").trim()
    return BibleBookmarkTextQuote(
        exact = exact,
        prefix = prefixForSelection(selection, verses),
        suffix = suffixForSelection(selection, verses),
    )
}

/** Up to [CONTEXT_LENGTH] characters immediately before the selection start. */
private fun prefixForSelection(
    selection: VerseSelection,
    verses: List<ChapterVerse>,
): String {
    val verse = verses[selection.startVerseIndex].text
    val before = verse.substring(0, selection.startOffset.coerceIn(0, verse.length))
    return if (selection.startOffset > 0 && before.isNotEmpty()) " $before".takeLast(CONTEXT_LENGTH)
    else before.takeLast(CONTEXT_LENGTH)
}

/** Up to [CONTEXT_LENGTH] characters immediately after the selection end. */
private fun suffixForSelection(
    selection: VerseSelection,
    verses: List<ChapterVerse>,
): String {
    val verse = verses[selection.endVerseIndex].text
    val after = verse.substring(selection.endOffset.coerceIn(0, verse.length))
    return if (selection.endOffset < verse.length && after.isNotEmpty()) " $after".take(CONTEXT_LENGTH)
    else after.take(CONTEXT_LENGTH)
}

private const val CONTEXT_LENGTH = 30

/**
 * Cumulative start offsets: `offsets[i]` = total chars in verses 0..i-1.
 * Basis for mapping (verse index, cleanOffset) → global character offset.
 */
private fun computeVerseStartOffsets(verses: List<ChapterVerse>): IntArray {
    val offsets = IntArray(verses.size)
    var running = 0
    verses.forEachIndexed { i, v ->
        offsets[i] = running
        running += v.text.length
    }
    return offsets
}

/** Maps a stored [BibleBookmark] (integer verse numbers) to a [VerseSelection] (indices). */
fun bookmarkToVerseSelection(bookmark: BibleBookmark, verses: List<ChapterVerse>): VerseSelection? {
    fun idxOf(num: Int): Int = verses.indexOfFirst { verseNumberOf(it) == num }
    val startIdx = idxOf(bookmark.startVerse)
    val endIdx = idxOf(bookmark.endVerse)
    if (startIdx < 0 || endIdx < 0) return null
    return VerseSelection(
        startIdx,
        bookmark.startOffset.coerceIn(0, verses[startIdx].text.length),
        endIdx,
        bookmark.endOffset.coerceIn(0, verses[endIdx].text.length),
    )
}

/**
 * Computes the [androidx.compose.ui.text.TextRange] (in the global offset space
 * of the composed selectables) for [sel], or null if there are no verses.
 *
 * The global offset is the cumulative length of the verse texts preceding the
 * target verse — exactly the space `SelectionState.select` resolves against:
 * `globalOffset = Σ length(verses[vi].text) for vi < targetVerse` + the clean
 * verse-relative offset. This assumes every verse is composed (the chapter
 * renders in a non-lazy Column); offsets are not clamped, since a clamped range
 * would silently truncate the selection.
 */
fun globalRangeForSelection(
    sel: VerseSelection,
    verses: List<ChapterVerse>,
): TextRange? {
    if (verses.isEmpty()) return null
    val offsets = computeVerseStartOffsets(verses)
    val gStart = offsets[sel.startVerseIndex] + sel.startOffset
    val gEnd = offsets[sel.endVerseIndex] + sel.endOffset
    return if (gStart < gEnd) TextRange(gStart, gEnd) else TextRange(gStart, gStart)
}

/**
 * Applies a [VerseSelection] to [SelectionState].
 *
 * When a selection starts at character offset 0 of a verse (and that verse is
 * not the first verse of the chapter), passing the exact global offset to
 * [SelectionState.select] causes Compose's offset lookup to match the upper
 * bound of the preceding verse, placing the start handle at the end of the
 * previous verse.
 *
 * To pin the handle to the correct verse, this function queries offset `gStart + 1`
 * to resolve the anchor to [sel]'s start verse, then updates the start anchor's
 * offset to 0.
 */
@Suppress("INVISIBLE_REFERENCE", "INVISIBLE_MEMBER")
fun selectVerseSelection(
    state: SelectionState,
    sel: VerseSelection,
    verses: List<ChapterVerse>,
) {
    if (verses.isEmpty()) return
    val range = globalRangeForSelection(sel, verses) ?: return

    if (sel.startOffset == 0 && sel.startVerseIndex > 0 && range.start < range.end) {
        state.select(TextRange(range.start + 1, range.end))
        val manager = state.manager
        val currentSel = state.selection
        if (manager != null && currentSel != null) {
            val correctedSelection = currentSel.copy(
                start = currentSel.start.copy(offset = 0)
            )
            manager.setSelection(correctedSelection)
        } else {
            state.selection = state.selection?.let { s ->
                s.copy(start = s.start.copy(offset = 0))
            }
        }
    } else {
        state.select(range)
    }
}
