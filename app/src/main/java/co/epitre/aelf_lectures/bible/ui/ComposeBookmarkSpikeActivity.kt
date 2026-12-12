package co.epitre.aelf_lectures.bible.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.text.selection.rememberSelectionState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.epitre.aelf_lectures.bible.data.bible.BibleController
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmark
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmarkColor
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmarkRepository

/**
 * Spike: Compose chapter reading with bookmark selection / restore.
 *
 * This throwaway activity validates the Compose selection API for the
 * Bible bookmark feature. Delete it when the results are conclusive.
 *
 * Validated against foundation 1.13.0 (BOM 2026.11.01) sources + official
 * samples jar (`SelectQuerySample`, `SelectThirdTextSample`):
 *
 *  1. Cross-verse text selection over a full chapter via [SelectionContainer]
 *  2. Verse numbers excluded from selection via [DisableSelection]
 *  3. Bookmark highlight spans (`AnnotatedString` + `SpanStyle(background=…)`)
 *  4. Programmatic restore: `selectionState.select(TextRange(globalStart, globalEnd))`
 *  5. Offset mapping: `(verse, cleanOffset)` → global [TextRange]
 *  6. Tap on a highlighted bookmark span → restore its selection (spike prototype)
 *
 * The global offset model (identical to `SelectionState.getSelectableTexts()`):
 *   globalOffset = Σ length(v.text) for verses before `verse`  +  cleanOffset
 *
 * Test matrix (see KDD):
 *  - Gn 1: moderate chapter (31 v) — cross-verse + full-verse restore
 *  - Ps 118: longest chapter (30 v) — §3 make-or-break non-lazy selection perf
 *  - Real stored bookmarks for the chapter (if any) validate the existing
 *    `(verse, offset)` persistence model compatibility.
 *
 * Known cosmetic quirk (not fixable without custom selection drawing):
 *   The Compose `SelectionContainer` paints its selection highlight as full
 *   line-rects, so the highlight covers the empty trailing space of each
 *   line — while bookmark `SpanStyle` highlights only the exact glyph
 *   ranges. Both are correct; they just look different.
 */
class ComposeBookmarkSpikeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                SpikeScreen()
            }
        }
    }
}

// ─── Data models ─────────────────────────────────────────────────────────────

private data class SpikeVerse(
    val verseNum: Int,   // integer verse number for bookmark offset math
    val ref: String,     // original ref (e.g. "1", "13a")
    val text: String,    // clean verse text
)

private data class SpikeBookmark(
    val id: String,
    val startVerse: Int,
    val startOffset: Int,
    val endVerse: Int,
    val endOffset: Int,
    val color: Color,
    val label: String,
)

// ─── Chapter loading ─────────────────────────────────────────────────────────

private fun loadChapterVerses(bookRef: String, chapterRef: String): List<SpikeVerse> =
    try {
        BibleController.getInstance()
            .getBookChapterVerses(bookRef, chapterRef)
            .map { v ->
                val ref = v.ref ?: "0"
                val intVerse = ref.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
                SpikeVerse(intVerse, ref, v.text)
            }
    } catch (_: Exception) {
        emptyList()
    }

/**
 * Cumulative start offsets: `offsets[i]` = total chars in verses 0..i-1.
 * Basis for mapping (verse, cleanOffset) → global offset.
 */
private fun computeVerseStartOffsets(verses: List<SpikeVerse>): IntArray {
    val offsets = IntArray(verses.size)
    var running = 0
    verses.forEachIndexed { i, v ->
        offsets[i] = running
        running += v.text.length
    }
    return offsets
}

/** Maps (verse, cleanOffset) → global offset in the concatenated selectable text. */
private fun toGlobalOffset(
    verseStartOffsets: IntArray,
    verses: List<SpikeVerse>,
    verse: Int,
    cleanOffset: Int,
): Int {
    val idx = verses.indexOfFirst { it.verseNum == verse }
    if (idx < 0) return 0
    return (verseStartOffsets[idx] + cleanOffset).coerceAtLeast(0)
}

private fun hexToColor(hex: String): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.Yellow)

// ─── Main screen ─────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpikeScreen() {
    val context = LocalContext.current
    val repo = remember { BibleBookmarkRepository.getInstance(context) }

    var bookRef by remember { mutableStateOf("Gn") }
    var chapterRef by remember { mutableStateOf("1") }
    val chapterLabel = "$bookRef $chapterRef"

    val verses = remember(bookRef, chapterRef) { loadChapterVerses(bookRef, chapterRef) }
    val displayVerses = remember(verses) {
        if (verses.isNotEmpty()) verses
        else listOf(
            SpikeVerse(1, "1", "In the beginning, God created the heavens and the earth."),
            SpikeVerse(2, "2", "The earth was without form, and void; and darkness was upon the face of the deep."),
            SpikeVerse(3, "3", "And God said: Be light made. And it was so."),
            SpikeVerse(4, "4", "And God made the light, and set it in the firmament of heaven to illuminate the earth."),
            SpikeVerse(5, "5", "And God called the light Day, and the darkness Night; and the evening and the morning were called the first day."),
            SpikeVerse(6, "6", "And God said: Let there be a firmament in the midst of the sky."),
            SpikeVerse(7, "7", "And God made the firmament, and divided the waters under the sky from those above it."),
            SpikeVerse(8, "8", "And God said: Let the waters under the sky be gathered together into one place."),
            SpikeVerse(9, "9", "And God called the gathering of waters Sea, and the dry land was called Earth."),
            SpikeVerse(10, "10", "And God said: Let the earth bring forth green herbs that may bear seed."),
        )
    }
    val verseStartOffsets = remember(displayVerses) { computeVerseStartOffsets(displayVerses) }

    val storedBookmarks = remember(bookRef, chapterRef, repo) {
        runCatching { repo.getBookmarksForChapter(bookRef, chapterRef) }.getOrDefault(emptyList())
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Compose Spike — $chapterLabel", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            // ── Chapter toggle (Gn 1 = moderate, Ps 118 = longest psalm) ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = { bookRef = "Gn"; chapterRef = "1" }) { Text("Gn 1") }
                OutlinedButton(onClick = { bookRef = "Ps"; chapterRef = "118" }) { Text("Ps 118 (long)") }
            }

            // key() resets selectionState cleanly when the chapter changes
            key(chapterLabel) {
                ChapterContent(
                    displayVerses = displayVerses,
                    verseStartOffsets = verseStartOffsets,
                    storedBookmarks = storedBookmarks,
                )
            }
        }
    }
}

// ─── Per-chapter content (owns selectionState) ──────────────────────────────

@Composable
private fun ChapterContent(
    displayVerses: List<SpikeVerse>,
    verseStartOffsets: IntArray,
    storedBookmarks: List<BibleBookmark>,
) {
    // Real stored bookmarks (validate existing offset model) or synthesized fallback.
    val bookmarks = remember(displayVerses, storedBookmarks) {
        if (storedBookmarks.isNotEmpty()) {
            storedBookmarks.map { bm ->
                SpikeBookmark(
                    id = bm.id,
                    startVerse = bm.startVerse,
                    startOffset = bm.startOffset,
                    endVerse = bm.endVerse,
                    endOffset = bm.endOffset,
                    color = hexToColor(BibleBookmarkColor.fromKey(bm.colorKey).lightHighlightHex),
                    label = bm.title.ifBlank { "bm v${bm.startVerse}–${bm.endVerse}" },
                )
            }
        } else if (displayVerses.size >= 3) {
            val v2Text = displayVerses[1].text
            val v3Text = displayVerses[2].text
            listOf(
                SpikeBookmark("syn-1", 1, 0, 2, minOf(v2Text.length, 20), Color(0xFFFFF59D), "v1–v2 cross"),
                SpikeBookmark("syn-2", 3, 0, 3, v3Text.length, Color(0xFFFFB74D), "v3 full"),
            )
        } else emptyList()
    }

    val selectionState = rememberSelectionState()
    val selectedTexts = selectionState.selectedTexts
    val selectedText = selectedTexts.joinToString(" ")

    Column(Modifier.fillMaxSize()) {
        // ── Status bar ──
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                Text(
                    text = "Verses: ${displayVerses.size}  ·  Bookmarks: ${bookmarks.size}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (selectedText.isNotEmpty()) {
                    Text(
                        text = "Selected: \"$selectedText\"",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // ── Control buttons ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            bookmarks.take(6).forEach { bm ->
                val gStart = toGlobalOffset(
                    verseStartOffsets, displayVerses,
                    bm.startVerse, bm.startOffset,
                )
                val gEnd = toGlobalOffset(
                    verseStartOffsets, displayVerses,
                    bm.endVerse, bm.endOffset,
                )
                OutlinedButton(onClick = { selectionState.select(TextRange(gStart, gEnd)) }) {
                    Text(bm.label)
                }
            }
            Button(onClick = { selectionState.clear() }) {
                Text("Clear")
            }
        }

        // ── Chapter content ──
        SelectionContainer(state = selectionState) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                displayVerses.forEach { verse ->
                    val overlapping = bookmarks.filter {
                        it.startVerse <= verse.verseNum && it.endVerse >= verse.verseNum
                    }
                    VerseRow(
                        verse = verse,
                        bookmarks = overlapping,
                        verseStartOffsets = verseStartOffsets,
                        allVerses = displayVerses,
                        selectionState = selectionState,
                    )
                }
            }
        }
    }
}

// ─── Verse row ───────────────────────────────────────────────────────────────

@Composable
private fun VerseRow(
    verse: SpikeVerse,
    bookmarks: List<SpikeBookmark>,
    verseStartOffsets: IntArray,
    allVerses: List<SpikeVerse>,
    selectionState: SelectionState,
) {
    // Build the AnnotatedString with highlight spans (no underline — see KDD refinement)
    val annotatedText = remember(verse, bookmarks) {
        buildAnnotatedString {
            append(verse.text)
            bookmarks.forEach { bm ->
                val localStart = if (bm.startVerse == verse.verseNum) bm.startOffset else 0
                val localEnd = if (bm.endVerse == verse.verseNum) bm.endOffset else verse.text.length
                val start = localStart.coerceIn(0, verse.text.length)
                val end = localEnd.coerceIn(0, verse.text.length)
                if (start < end) {
                    addStyle(
                        style = SpanStyle(background = bm.color.copy(alpha = 0.45f)),
                        start = start,
                        end = end,
                    )
                }
            }
        }
    }

    // Pre-computed local ranges for tap detection (per bookmark)
    val localRanges = remember(bookmarks, verse.verseNum) {
        bookmarks.map { bm ->
            val localStart = if (bm.startVerse == verse.verseNum) bm.startOffset else 0
            val localEnd = if (bm.endVerse == verse.verseNum) bm.endOffset else verse.text.length
            bm.id to TextRange(
                localStart.coerceIn(0, verse.text.length),
                localEnd.coerceIn(0, verse.text.length),
            )
        }
    }

    // Layout result for tap → offset mapping
    val layoutResult = remember { mutableStateOf<TextLayoutResult?>(null) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // Verse number — excluded from selection
        DisableSelection {
            Text(
                text = verse.ref,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = Color.Gray,
                modifier = Modifier.width(30.dp),
                textAlign = TextAlign.End,
            )
        }

        // Verse text — selectable, with highlight spans, and tap-to-restore
        // on any highlight range.
        BasicText(
            text = annotatedText,
            modifier = Modifier
                .weight(1f)
                .pointerInput(verse.ref) {
                    detectTapGestures { offset ->
                        val result = layoutResult.value ?: return@detectTapGestures
                        val localOffset = result.getOffsetForPosition(offset)
                        if (localOffset < 0 || localOffset > verse.text.length) return@detectTapGestures
                        val bmId = localRanges.firstNotNullOfOrNull { (id, range) ->
                            if (localOffset in range) id else null
                        } ?: return@detectTapGestures
                        // Map local (verse, offset) → global and restore the selection
                        val bm = bookmarks.firstOrNull { it.id == bmId } ?: return@detectTapGestures
                        val gStart = toGlobalOffset(verseStartOffsets, allVerses, bm.startVerse, bm.startOffset)
                        val gEnd = toGlobalOffset(verseStartOffsets, allVerses, bm.endVerse, bm.endOffset)
                        selectionState.select(TextRange(gStart, gEnd))
                    }
                },
            onTextLayout = { layoutResult.value = it },
            style = TextStyle(
                fontSize = 16.sp,
                lineHeight = 24.sp,
            ),
        )
    }
}
