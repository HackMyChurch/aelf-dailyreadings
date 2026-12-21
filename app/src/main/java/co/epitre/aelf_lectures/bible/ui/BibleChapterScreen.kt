package co.epitre.aelf_lectures.bible.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.foundation.text.contextmenu.modifier.filterTextContextMenuComponents
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.text.selection.rememberSelectionState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

import co.epitre.aelf_lectures.R
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmark
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmarkColor
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmarkRepository

import kotlin.math.hypot

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.milliseconds

/**
 * Pure-Compose rendering of a Bible chapter.
 *
 * Faithful to the legacy WebView CSS (`css/common.css` + `css/theme-light.css` /
 * `css/theme-dark.css`), replaced by [BibleChapterScreen]:
 *  - centered column, max width 450dp scaled by zoom (letterboxed on wide screens)
 *  - bold chapter title (h3), 15px body text, 10px red verse numbers in a left gutter
 *  - light/dark palette taken straight from the theme CSS
 *  - the whole chapter is selectable in one [SelectionContainer]; the title and
 *    the verse numbers are excluded from selection (matching `user-select: none`)
 *  - tap-to-focus: tapping a verse marks it with an accent bar along its left
 *    edge (CSS `.line:focus`), helping the reader keep track of their place
 *  - pinch-to-zoom: a two-finger pinch scales the text live and persists the
 *    zoom (100..700%), mirroring ReadingPinchToZoomListener
 *  - bookmark display and edition: bookmarks are painted as colored highlights
 *    over the verse text and can be created/edited via the selection context menu
 *
 * Deferred to a later iteration:
 *  - automatic verse highlight on incoming link
 *  - automatic keyword underline when coming from search
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BibleChapterScreen(
    chapter: ChapterContent,
    zoomLevel: Int,
    nightMode: Boolean,
    initialFocusedVerse: Int = -1,
    pinchToZoomEnabled: Boolean = true,
    bookmarks: List<BibleBookmark> = emptyList(),
    targetBookmarkId: String = "",
    referenceVerseNumbers: Set<Int> = emptySet(),
    onZoomChanged: (Int) -> Unit = {},
    bookRef: String = "",
    chapterRef: String = "",
    repository: BibleBookmarkRepository? = null,
) {
    // Zoom is a percentage (100..700). [zoomLevel] is the seed and carries
    // external changes (e.g. the font-size setting); [zoom] is the live value
    // the reader drives with a pinch — updated in place for smooth, same-frame
    // re-layout — and reported up through [onZoomChanged] to be persisted.
    var zoom by remember { mutableIntStateOf(zoomLevel) }
    LaunchedEffect(zoomLevel) { zoom = zoomLevel }

    val scale = zoom / 100f
    val m = chapterMetrics(scale)

    val background = if (nightMode) DarkBackground else LightBackground
    val text = if (nightMode) DarkText else LightText
    val verseNumber = if (nightMode) DarkVerseNumber else LightVerseNumber

    // The title shares the verse body's left edge (the "virtual line" that
    // starts after the verse-number gutter).
    val titleStart = m.gutterWidth

    // Dynamic system-bar inset. The chapter scrolls edge-to-edge: verses pass
    // under the navigation bar, but the list's *content* padding reserves the
    // nav-bar height at the bottom so the last verse is never hidden behind it
    // (matching the pattern used by BibleSearchFragment / BibleMenuScreen).
    val bottomNavInset = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()

    val selectionState = rememberSelectionState()

    // The bookmark currently being edited (its id), or null. Set when the
    // user taps an existing bookmark's highlight to re-select it; cleared
    // on save, delete, or when the reader taps outside the selection.
    var editingBookmarkId by remember { mutableStateOf<String?>(null) }

    /**
     * Saves the current text selection as a bookmark. If [editingBookmarkId]
     * is set, the existing bookmark is updated in place (same id, new range);
     * otherwise a new bookmark is created. Mirrors the legacy WebView
     * `saveCurrentSelection()` + `updateBookmark()` cycle.
     */
    val saveBookmark: (TextContextMenuSession.() -> Unit)? =
        if (repository != null && bookRef.isNotEmpty() && chapterRef.isNotEmpty()) {
            val repo = repository
            { /* called with TextContextMenuSession as receiver */
                val verses = chapter.verses
                val spans = selectionState.selectedTexts.map { it.text }
                val sel = if (spans.size == 1) {
                    resolveSingleVerseSelection(selectionState, verses)
                        ?: mapSelectionToVerses(spans, verses)
                } else {
                    mapSelectionToVerses(spans, verses)
                }
                if (sel != null) {
                    val quote = textQuoteForSelection(sel, spans, verses)
                    val existingId = editingBookmarkId
                    // Update the existing bookmark in place (keep its annotation fields),
                    // or create a new one.
                    val bookmark = if (existingId != null) {
                        val existing = bookmarks.firstOrNull { it.id == existingId }
                        existing?.copy(
                            startVerse = verseNumberOf(verses[sel.startVerseIndex]),
                            startOffset = sel.startOffset,
                            endVerse = verseNumberOf(verses[sel.endVerseIndex]),
                            endOffset = sel.endOffset,
                            exact = quote.exact,
                            prefix = quote.prefix,
                            suffix = quote.suffix,
                            updatedAt = System.currentTimeMillis(),
                        ) ?: BibleBookmark(
                            id = existingId,
                            bookRef = bookRef,
                            chapterRef = chapterRef,
                            startVerse = verseNumberOf(verses[sel.startVerseIndex]),
                            startOffset = sel.startOffset,
                            endVerse = verseNumberOf(verses[sel.endVerseIndex]),
                            endOffset = sel.endOffset,
                            exact = quote.exact,
                            prefix = quote.prefix,
                            suffix = quote.suffix,
                        )
                    } else {
                        BibleBookmark(
                            id = java.util.UUID.randomUUID().toString(),
                            bookRef = bookRef,
                            chapterRef = chapterRef,
                            startVerse = verseNumberOf(verses[sel.startVerseIndex]),
                            startOffset = sel.startOffset,
                            endVerse = verseNumberOf(verses[sel.endVerseIndex]),
                            endOffset = sel.endOffset,
                            exact = quote.exact,
                            prefix = quote.prefix,
                            suffix = quote.suffix,
                        )
                    }
                    close()
                    selectionState.clear()
                    editingBookmarkId = null
                    runCatching { repo.saveBookmark(bookmark) }
                }
            }
        } else null

    /**
     * Deletes the bookmark currently being edited. Only available when
     * [editingBookmarkId] is set (i.e. the user tapped an existing bookmark's
     * highlight to enter edit mode).
     */
    val deleteBookmark: (TextContextMenuSession.() -> Unit)? =
        if (repository != null && editingBookmarkId != null) {
            val repo = repository
            val bmId = editingBookmarkId!!
            { /* called with TextContextMenuSession as receiver */
                close()
                selectionState.clear()
                editingBookmarkId = null
                runCatching { repo.deleteBookmark(bmId) }
            }
        } else null

    // The bookmark whose annotation sheet is open (color / title / note), or null.
    var annotatingBookmarkId by remember { mutableStateOf<String?>(null) }
    // Annotation edits held in memory while the sheet is open; committed to the
    // repository on save, discarded on cancel/dismiss.
    var annotatingBookmark by remember { mutableStateOf<BibleBookmark?>(null) }
    // The selection range changed while the sheet was open; committed on save.
    var pendingRangeChange by remember { mutableStateOf<VerseSelection?>(null) }

    // Latest known state of the bookmark being annotated (kept in sync with the
    // bookmarks list), so the sheet never edits a stale snapshot.
    val storedAnnotatingBookmark = annotatingBookmarkId?.let { id ->
        bookmarks.firstOrNull { it.id == id }
    }
    // The bookmark shown in the sheet: in-memory edits if any, else the stored one.
    val sheetBookmark = annotatingBookmark ?: storedAnnotatingBookmark

    // Seed the in-memory annotation state when the sheet opens.
    LaunchedEffect(annotatingBookmarkId) {
        annotatingBookmark = storedAnnotatingBookmark
        pendingRangeChange = null
    }

    /**
     * Opens the annotation sheet for the bookmark currently being edited.
     * Only available in edit mode ([editingBookmarkId] set), alongside the
     * "Enregistrer" / "Supprimer" entries.
     */
    val annotateBookmark: (TextContextMenuSession.() -> Unit)? =
        if (editingBookmarkId != null) {
            {
                close()
                annotatingBookmarkId = editingBookmarkId
            }
        } else null

    // The save button's label depends on whether we're editing an existing
    // bookmark (→ "Enregistrer") or creating a new one (→ "Ajouter un signet").
    val saveBookmarkLabel = if (editingBookmarkId != null)
        stringResource(R.string.action_bookmark_save)
    else stringResource(R.string.action_bookmark_add)
    val annotateBookmarkLabel = stringResource(R.string.action_bookmark_annotate)
    val deleteBookmarkLabel = stringResource(R.string.action_bookmark_delete)

    // The verse the reader is currently reading; tapping a verse moves the
    // focus bar there (CSS `.line:focus`). -1 = nothing focused yet.
    var focusedVerse by remember { mutableIntStateOf(initialFocusedVerse) }

    // The whole chapter renders in a plain (non-lazy) Column with
    // verticalScroll. A lazy list cannot host a selection spanning verses
    // that are not composed (SelectionState.select only resolves ranges over
    // *composed* selectables), which made long-bookmark edits fragile; with
    // every verse composed the selection always covers the full span.
    val chapterScrollState = rememberScrollState()

    // The selection to restore once the reader taps a bookmark highlight; null
    // when no restore is pending. Doubles as the "restore in progress" guard:
    // select() applies asynchronously, and the intermediate empty-selection
    // observations must not tear down the edit session (see the dismiss effect).
    var pendingRestore by remember { mutableStateOf<VerseSelection?>(null) }

    /**
     * One-shot restore: apply the bookmark's full selection. Every verse is
     * composed, so the global range covers the whole span; the selection is
     * re-applied for a few frames because `select` silently no-ops while the
     * context menu / selectables are (re)registering with the selection
     * manager.
     */
    LaunchedEffect(pendingRestore) {
        val sel = pendingRestore ?: return@LaunchedEffect

        val spanCount = sel.endVerseIndex - sel.startVerseIndex + 1
        var covered = false
        var attempts = 0
        withTimeoutOrNull(EDIT_RESTORE_TIMEOUT_MS) {
            while (!covered && attempts < EDIT_RESTORE_POLL_ATTEMPTS) {
                awaitFrame()
                selectVerseSelection(selectionState, sel, chapter.verses)
                covered = selectionState.selectedTexts.size >= spanCount
                attempts++
            }
        }

        pendingRestore = null
    }

    // Restore a bookmark's selection when the user taps its highlight. Tapping
    // while another bookmark is being edited only dismisses the edit, exactly
    // like a tap outside the current selection.
    val onBookmarkHighlightTap: (String) -> Unit = onBookmarkHighlightTap@{ bookmarkId ->
        if (editingBookmarkId != null && bookmarkId != editingBookmarkId) {
            pendingRestore = null
            selectionState.clear()
            editingBookmarkId = null
            return@onBookmarkHighlightTap
        }
        val bm = bookmarks.firstOrNull { it.id == bookmarkId } ?: return@onBookmarkHighlightTap
        val sel = bookmarkToVerseSelection(bm, chapter.verses) ?: return@onBookmarkHighlightTap

        editingBookmarkId = bookmarkId
        pendingRestore = sel
    }

    // In edit mode, tint the selection with the edited bookmark's colors; otherwise
    // match the legacy WebView's ::selection highlight.
    // While the annotation sheet is open, the in-memory color takes precedence so
    // swatch taps give immediate visual feedback (rolled back on cancel).
    val editingBookmark = editingBookmarkId?.let { id ->
        (sheetBookmark ?: bookmarks.firstOrNull { it.id == id })
    }
    val defaultSelectionColors = LocalTextSelectionColors.current
    val selectionColors = remember(editingBookmark, nightMode, defaultSelectionColors) {
        val bookmarkColor = editingBookmark?.let { BibleBookmarkColor.fromKey(it.colorKey) }
        if (bookmarkColor != null) {
            // Handles use the saturated icon hex (pastel highlights are near-invisible as glyphs).
            TextSelectionColors(
                handleColor = Color(android.graphics.Color.parseColor(bookmarkColor.iconHex(nightMode))),
                backgroundColor = Color(android.graphics.Color.parseColor(bookmarkColor.highlightHex(nightMode))),
            )
        } else {
            // Match the legacy CSS ::selection highlight (M3's default tints it
            // with the red accent); keep the themed handle color.
            TextSelectionColors(
                handleColor = defaultSelectionColors.handleColor,
                backgroundColor = if (nightMode) DarkSelectionHighlight else LightSelectionHighlight,
            )
        }
    }

    // Cancel editing when the reader dismisses the selection (tap outside). A
    // pending restore of the *current* bookmark's own selection keeps the edit
    // alive through the transient empty-selection window.
    val selectionIsEmpty = selectionState.selectedTexts.isEmpty()
    val restoringOwnSelection = pendingRestore?.let { sel ->
        editingBookmarkId?.let { id ->
            bookmarks.firstOrNull { it.id == id }?.let { bm ->
                bookmarkToVerseSelection(bm, chapter.verses) == sel
            }
        } ?: false
    } ?: false
    LaunchedEffect(selectionIsEmpty, pendingRestore) {
        if (!restoringOwnSelection && selectionIsEmpty && editingBookmarkId != null) {
            editingBookmarkId = null
        }
    }
    // True once the scroll animation has completed and the fade should start.
    // Gates both the bookmark flash and the reference background fade.
    var flashTriggered by remember { mutableStateOf(false) }

    // Index of the target verse in the verses list. The chapter title
    // occupies item 0, so verses start at index 1. The bookmark target has
    // priority; the reference is a fallback when no bookmark is specified.
    // Requester attached to the target verse (incoming bookmark / reference
    // link), used by the effect above to scroll it into view.
    val targetVerseRequester = remember {
        androidx.compose.foundation.relocation.BringIntoViewRequester()
    }

    val targetVerseIndex = remember(targetBookmarkId, bookmarks, referenceVerseNumbers, chapter) {
        // Bookmark target (takes precedence)
        if (targetBookmarkId.isNotEmpty()) {
            val targetBm = bookmarks.firstOrNull { it.id == targetBookmarkId }
                ?: return@remember -1
            val verseIdx = chapter.verses.indexOfFirst { verseNumberOf(it) == targetBm.startVerse }
            if (verseIdx >= 0) return@remember verseIdx
        }
        // Reference fallback: first verse covered by the reference
        if (referenceVerseNumbers.isNotEmpty()) {
            val verseIdx = chapter.verses.indexOfFirst { verseNumberOf(it) in referenceVerseNumbers }
            if (verseIdx >= 0) return@remember verseIdx
        }
        -1
    }

    LaunchedEffect(chapterScrollState, targetVerseIndex) {
        if (targetVerseIndex >= 0) {
            flashTriggered = false // reset so the fade only plays for this navigation
            delay(200) // wait for initial layout
            // Scroll the target verse to the top of the viewport (using a tall rect
            // forces bringIntoView to align the top edge of the target verse).
            targetVerseRequester.bringIntoView(Rect(0f, 0f, 0f, 10000f))
            delay(100) // wait for the scroll to settle
            flashTriggered = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .pointerInput(pinchToZoomEnabled) {
                if (!pinchToZoomEnabled) return@pointerInput

                awaitPointerEventScope {
                    var baseZoom = 0
                    var haveBase = false
                    var baseDistance = 0f
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val changes = event.changes
                        val pressed = changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            // Two fingers down: this is a pinch.
                            val distance = hypot(
                                (pressed[0].position.x - pressed[1].position.x).toDouble(),
                                (pressed[0].position.y - pressed[1].position.y).toDouble(),
                            ).toFloat()
                            if (!haveBase) {
                                baseZoom = zoom
                                baseDistance = distance
                                haveBase = true
                            }
                            if (baseDistance > 0f) {
                                val newZoom = (baseZoom * distance / baseDistance).toInt()
                                    .coerceIn(MIN_ZOOM_LEVEL, MAX_ZOOM_LEVEL)
                                if (newZoom != zoom) {
                                    zoom = newZoom
                                    onZoomChanged(newZoom)
                                }
                            }
                            // Consume so the inner scroll / verse taps don't also react.
                            changes.forEach { it.consume() }
                        } else {
                            // One (or zero) finger: release the pinch and let the event
                            // pass through to scrolling and verse taps.
                            haveBase = false
                        }
                    }
                }
            },
    ) {
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxSize()
                .widthIn(max = m.maxWidth)
                .padding(screenMargin),
        ) {
            // Verse list — the title is item 0 (not selectable, CSS: h3 user-select:none),
            // verses start at item 1 and are selectable.
            //
            // The top and bottom margins are [LazyColumn] *content* padding rather
            // than outer padding on this Column: that way the chapter title starts
            // below the top edge but verses scroll all the way to the top (no dead
            // band), and the bottom reserves the nav-bar height so the last verse
            // clears the system bar while verses still scroll beneath it.
            CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                SelectionContainer(
                    state = selectionState,
                    modifier = Modifier
                        .filterTextContextMenuComponents { component ->
                            component.key === TextContextMenuKeys.CopyKey ||
                                component.key === AddBookmarkKey ||
                                (annotateBookmark != null && component.key === AnnotateBookmarkKey) ||
                                (deleteBookmark != null && component.key === DeleteBookmarkKey)
                        }
                        .appendTextContextMenuComponents {
                            if (saveBookmark != null) {
                                item(
                                    key = AddBookmarkKey,
                                    label = saveBookmarkLabel,
                                    leadingIcon = 0,
                                    onClick = saveBookmark,
                                )
                            }
                            if (annotateBookmark != null) {
                                item(
                                    key = AnnotateBookmarkKey,
                                    label = annotateBookmarkLabel,
                                    leadingIcon = 0,
                                    onClick = annotateBookmark,
                                )
                            }
                            if (deleteBookmark != null) {
                                item(
                                    key = DeleteBookmarkKey,
                                    label = deleteBookmarkLabel,
                                    leadingIcon = 0,
                                    onClick = deleteBookmark,
                                )
                            }
                        },
                ) {
                // The whole chapter composes in one scrollable Column: every
                // verse is a composed selectable, so a selection can span any
                // number of verses (a lazy list cannot host a selection over
                // uncomposed items).
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(chapterScrollState),
                    verticalArrangement = Arrangement.spacedBy(m.verseGap),
                ) {
                    DisableSelection {
                        Text(
                            text = chapter.title,
                            fontSize = m.titleFont,
                            fontWeight = FontWeight.Bold,
                            color = text,
                            modifier = Modifier.padding(
                                start = titleStart,
                                top = contentTopPadding,
                                bottom = m.titleBottom,
                            ),
                        )
                    }
                    chapter.verses.forEachIndexed { index, verse ->
                        VerseLine(
                            verse = verse,
                            isFocused = index == focusedVerse,
                            textColor = text,
                            verseNumberColor = verseNumber,
                            metrics = m,
                            // While the sheet is open, the in-memory bookmark (with
                            // its live color) overrides the stored one so swatch
                            // taps repaint the highlight immediately.
                            bookmarks = sheetBookmark?.let { live ->
                                bookmarks.map { if (it.id == live.id) live else it }
                            } ?: bookmarks,
                            isDark = nightMode,
                            editingBookmarkId = editingBookmarkId,
                            onBookmarkHighlightTap = onBookmarkHighlightTap,
                            targetBookmarkId = targetBookmarkId,
                            flashTriggered = flashTriggered,
                            isReferenceHighlighted = verseNumberOf(verse) in referenceVerseNumbers,
                            onFocused = { focusedVerse = index },
                            bringIntoViewModifier = if (index == targetVerseIndex) {
                                Modifier.bringIntoViewRequester(targetVerseRequester)
                            } else {
                                Modifier
                            },
                        )
                    }
                    // Bottom spacer so the last verse clears the nav bar.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(contentBottomPadding + bottomNavInset),
                    )
                }
                }
            }
        }
    }

    // Capture selection changes made while the sheet is open (the context menu
    // is dismissed, so the reader can still drag the selection handles). Only
    // records a change when the selection differs from the bookmark's stored
    // range — the restored selection must not count as an edit.
    val sheetOpen = annotatingBookmarkId != null
    LaunchedEffect(sheetOpen, selectionState.selectedTexts) {
        if (!sheetOpen || editingBookmarkId == null) return@LaunchedEffect
        val spans = selectionState.selectedTexts.map { it.text }
        if (spans.isEmpty()) return@LaunchedEffect
        val sel = if (spans.size == 1) {
            resolveSingleVerseSelection(selectionState, chapter.verses)
                ?: mapSelectionToVerses(spans, chapter.verses)
        } else {
            mapSelectionToVerses(spans, chapter.verses)
        } ?: return@LaunchedEffect
        val stored = bookmarks.firstOrNull { it.id == editingBookmarkId } ?: return@LaunchedEffect
        val storedSel = bookmarkToVerseSelection(stored, chapter.verses) ?: return@LaunchedEffect
        if (sel == storedSel) return@LaunchedEffect
        pendingRangeChange = sel
    }

    // Annotation sheet (color / title / note) for the bookmark being edited.
    sheetBookmark?.let { bookmark ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val scope = rememberCoroutineScope()
        ModalBottomSheet(
            onDismissRequest = {
                // Dismiss = cancel: roll back annotation edits and any selection
                // change; the bookmark stays in edit mode as visual feedback.
                scope.launch { sheetState.hide() }.invokeOnCompletion {
                    annotatingBookmarkId = null
                }
            },
            sheetState = sheetState,
            dragHandle = { }
        ) {
            BookmarkEditSheet(
                bookmark = bookmark,
                onLiveChange = { updated ->
                    // Hold edits in memory; persisted only on save.
                    annotatingBookmark = updated
                },
                onSave = { updated ->
                    // Commit annotation + any selection-range change in one go.
                    val repo = repository
                    val change = pendingRangeChange
                    val verses = chapter.verses
                    val toSave = if (change == null) {
                        updated
                    } else {
                        val startIdx = change.startVerseIndex
                        val endIdx = change.endVerseIndex
                        if (startIdx in verses.indices && endIdx in verses.indices) {
                            val spans = selectionState.selectedTexts.map { it.text }
                            val quote = textQuoteForSelection(change, spans, verses)
                            updated.copy(
                                startVerse = verseNumberOf(verses[startIdx]),
                                startOffset = change.startOffset,
                                endVerse = verseNumberOf(verses[endIdx]),
                                endOffset = change.endOffset,
                                exact = quote.exact,
                                prefix = quote.prefix,
                                suffix = quote.suffix,
                                updatedAt = System.currentTimeMillis(),
                            )
                        } else {
                            updated
                        }
                    }
                    if (repo != null) {
                        runCatching { repo.saveBookmark(toSave) }
                    }
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        // Edit mode dismissed as visual feedback that all was saved.
                        annotatingBookmarkId = null
                        editingBookmarkId = null
                        selectionState.clear()
                    }
                },
                onCancel = {
                    // Cancel = roll back annotation edits and selection changes;
                    // the bookmark remains in edit mode.
                    scope.launch { sheetState.hide() }.invokeOnCompletion {
                        annotatingBookmarkId = null
                    }
                }
            )
        }
    }
}

@Composable
private fun VerseLine(
    bringIntoViewModifier: Modifier = Modifier,
    verse: ChapterVerse,
    isFocused: Boolean,
    textColor: Color,
    verseNumberColor: Color,
    metrics: ChapterMetrics,
    bookmarks: List<BibleBookmark>,
    isDark: Boolean,
    editingBookmarkId: String? = null,
    onBookmarkHighlightTap: (String) -> Unit,
    targetBookmarkId: String = "",
    flashTriggered: Boolean = false,
    isReferenceHighlighted: Boolean = false,
    onFocused: () -> Unit,
) {
    val verseNum = verseNumberOf(verse)
    // Per-verse highlight ranges for each bookmark that overlaps this verse:
    // (start, end, color) in the verse's own text. startOffset / endOffset are
    // stored verse-relative, so they map directly (clamped) onto this verse's
    // text. Each bookmark keeps its own highlight color.
    val bookmarkRanges = remember(bookmarks, verseNum, verse.text, isDark, editingBookmarkId) {
        if (verseNum < 0) emptyList()
        else bookmarks.filter { it.id != editingBookmarkId }.mapNotNull { bm ->
            if (bm.startVerse > verseNum || bm.endVerse < verseNum) null
            else {
                val localStart = if (bm.startVerse == verseNum) bm.startOffset else 0
                val localEnd = if (bm.endVerse == verseNum) bm.endOffset else verse.text.length
                Triple(
                    localStart.coerceIn(0, verse.text.length),
                    localEnd.coerceIn(0, verse.text.length),
                    Color(android.graphics.Color.parseColor(
                        BibleBookmarkColor.fromKey(bm.colorKey).highlightHex(isDark),
                    )),
                )
            }
        }.filter { (s, e, _) -> s < e }
    }
    // Layout result for tap → offset mapping (set by onTextLayout on the
    // BasicText below). Stored in a plain (non-state) box so updating it on
    // every layout (e.g. during pinch zoom) does not trigger recomposition.
    val layoutBox = remember { arrayOfNulls<TextLayoutResult>(1) }

    // Local bookmark id → (start, end) ranges for tap hit-testing on this
    // verse's text. Used to detect whether a tap lands on a bookmark highlight
    // and to re-select that bookmark (entering edit mode).
    val bookmarkLocalRanges = remember(bookmarks, verseNum) {
        if (verseNum < 0) emptyList()
        else bookmarks.mapNotNull { bm ->
            if (bm.startVerse > verseNum || bm.endVerse < verseNum) null
            else {
                val localStart = if (bm.startVerse == verseNum) bm.startOffset else 0
                val localEnd = if (bm.endVerse == verseNum) bm.endOffset else verse.text.length
                bm.id to TextRange(
                    localStart.coerceIn(0, verse.text.length),
                    localEnd.coerceIn(0, verse.text.length),
                )
            }
        }
    }
    // The target bookmark's range within this verse (start, end, color), or null
    // if the target bookmark does not overlap this verse. Used to drive the CSS-like
    // flash animation on navigation.
    val targetRange: Triple<Int, Int, Color>? =
        remember(bookmarks, verseNum, targetBookmarkId, verse.text, isDark) {
            if (targetBookmarkId.isEmpty()) null
            else bookmarks.firstOrNull { it.id == targetBookmarkId }?.let { bm ->
                if (bm.startVerse > verseNum || bm.endVerse < verseNum) null
                else {
                    val localStart = if (bm.startVerse == verseNum) bm.startOffset else 0
                    val localEnd = if (bm.endVerse == verseNum) bm.endOffset else verse.text.length
                    val color = Color(android.graphics.Color.parseColor(
                        BibleBookmarkColor.fromKey(bm.colorKey).highlightHex(isDark),
                    ))
                    Triple(
                        localStart.coerceIn(0, verse.text.length),
                        localEnd.coerceIn(0, verse.text.length),
                        color,
                    ).takeIf { (s, e, _) -> s < e }
                }
            }
        }
    // Progressively highlight the reference or bookmark when it enters the screen for the first time
    val hasHighlight = targetRange != null || isReferenceHighlighted
    val highlightAlpha = remember {
        Animatable(if (hasHighlight && flashTriggered) 1f else if (hasHighlight) 0.35f else 1f)
    }
    LaunchedEffect(flashTriggered, hasHighlight) {
        if (hasHighlight && flashTriggered && highlightAlpha.value < 1f) {
            highlightAlpha.animateTo(1f, animationSpec = tween(250, easing = LinearEasing))
        }
    }
    // Annotated verse body: the plain text, with a highlight background span
    // painted over each bookmarked range. The target bookmark's range uses
    // flashAlpha so it fades in after scrolling.
    val bodyAnnotated = remember(verse.text, bookmarkRanges, highlightAlpha.value, targetRange) {
        buildAnnotatedString {
            append(verse.text)
            bookmarkRanges.forEach { (s, e, color) ->
                val effectiveColor = if (
                    targetRange != null && s == targetRange.first && e == targetRange.second
                ) color.copy(alpha = highlightAlpha.value) else color
                addStyle(SpanStyle(background = effectiveColor), start = s, end = e)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(bringIntoViewModifier),
        verticalAlignment = Alignment.Top,
    ) {
        // Verse number gutter — always reserved, so the verse body (and the
        // title) all share the same left edge. The number is right-aligned
        // within the gutter and excluded from selection (CSS: user-select: none).
        Box(
            modifier = Modifier
                .width(metrics.gutterWidth)
                .padding(end = metrics.numberGap),
        ) {
            if (verse.ref.isNotEmpty()) {
                DisableSelection {
                    Text(
                        text = verse.ref,
                        fontSize = metrics.verseNumberFont,
                        lineHeight = metrics.lineHeight,
                        color = verseNumberColor,
                        textAlign = TextAlign.Right,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // Verse body — selectable; takes the remaining width. Rendered as a
        // [BasicText] so bookmark highlight spans can be painted over the text.
        // When this verse is focused, an accent bar is painted along its left
        // edge (CSS `.line:focus` → accent left border). When highlighted by
        // a reference, a red background is painted behind the verse text
        // (CSS `background-color: #bf2329`), fading in via [referenceAlpha].
        BasicText(
            text = bodyAnnotated,
            style = TextStyle(
                fontSize = metrics.bodyFont,
                lineHeight = metrics.lineHeight,
                color = textColor,
            ),
            onTextLayout = { layoutBox[0] = it },
            modifier = Modifier
                .weight(1f)
                .pointerInput(bookmarks) {
                    // A plain tap on the verse body either (a) re-selects a
                    // bookmark the reader tapped on its highlight, or (b)
                    // moves the focus bar to this verse. Using
                    // detectTapGestures (rather than clickable) keeps it
                    // from fighting the SelectionContainer's long-press.
                    detectTapGestures { tapOffset ->
                        val result = layoutBox[0]
                        val localOffset = result?.getOffsetForPosition(tapOffset)
                        if (localOffset != null && localOffset in 0..verse.text.length) {
                            val hitBmId = bookmarkLocalRanges
                                .firstNotNullOfOrNull { (id, range) ->
                                    if (localOffset in range) id else null
                                }
                            if (hitBmId != null) {
                                onBookmarkHighlightTap(hitBmId)
                                return@detectTapGestures
                            }
                        }
                        onFocused()
                    }
                }
                .background(
                    if (isReferenceHighlighted) {
                        referenceBaseColor(isDark).copy(alpha = REFERENCE_BG_ALPHA * highlightAlpha.value)
                    } else {
                        Color.Transparent
                    },
                )
                .drawBehind {
                    if (isFocused) {
                        drawRect(
                            color = verseNumberColor,
                            topLeft = Offset(-4.dp.toPx(), 0.0f),
                            size = Size(FOCUS_BAR_WIDTH.toPx(), size.height),
                        )
                    }
                },
        )
    }
}

/** Verse as rebuilt from the database: number (ref) + normalized text. */
data class ChapterVerse(
    val ref: String,
    val text: String,
)

/** A fully loaded chapter: title + ordered verses. */
data class ChapterContent(
    val title: String,
    val verses: List<ChapterVerse>,
)

// ─── Palette (from css/theme-light.css and css/theme-dark.css) ───────────────

private val LightBackground = Color(0xFFEFE3CE)  // rgba(239,227,206,1)
private val LightText = Color(0xFF5D451A)        // rgba(93,69,26,1)
private val LightVerseNumber = Color(0xFFBF2329) // rgba(191,35,41,1)

private val DarkBackground = Color(0xFF1D1E23)
private val DarkText = Color(0xFFF8F7FA)
private val DarkVerseNumber = Color(0xFFF9787E)

// Text selection highlight, matching the legacy CSS ::selection background.
private val LightSelectionHighlight = Color(0x1F5D451A) // rgba(93,69,26,.12)
private val DarkSelectionHighlight = Color(0x4DEFE9DE) // rgba(239,233,222,.3)

/** Reference background base color (opaque); the tint alpha is applied separately. */
private fun referenceBaseColor(isDark: Boolean): Color =
    if (isDark) Color(0xFFF9787E) else Color(0xFFBF2329)

/** Reference background tint alpha (≈ 0x40/0xFF), matching the CSS overlay. */
private const val REFERENCE_BG_ALPHA = 0.25f

// ─── Layout metrics ──────────────────────────────────────────────────────────

/**
 * All layout metrics for a chapter screen, derived from the zoom [scale].
 *
 * Font sizes, the verse-number gutter and inter-element spacing grow with the
 * zoom so the reading scales up. The outer screen margins ([screenMargin]) are
 * fixed constants and do not.
 */
private fun chapterMetrics(scale: Float) = ChapterMetrics(
    maxWidth        = 450.dp * scale,
    titleFont       = 20.sp  * scale,
    bodyFont        = 15.sp  * scale,
    verseNumberFont = 10.sp  * scale,
    lineHeight      = 15.sp  * scale * 1.2f,
    verseGap        = 5.dp   * scale,
    titleBottom     = 16.dp  * scale,
    // Gap between the verse number and the body, sized relative to the verse
    // number's font size so it scales with the zoom.
    numberGap       = (verseNumberBaseDp(scale) * NUMBER_GAP_FACTOR).dp,
    // Reserved gutter that always holds GUTTER_DIGITS digits plus the number
    // gap. The verse-number Text is right-aligned inside (gutterWidth -
    // numberGap), so the gutter grows leftward to fit that many digits on one
    // line and the body keeps its virtual line. Scales with the font.
    gutterWidth     = (verseNumberBaseDp(scale)
            * (GUTTER_DIGITS * DIGIT_WIDTH_FACTOR + NUMBER_GAP_FACTOR)).dp,
)

/** Baseline dp value of the verse-number font, in steps of the zoom [scale]. */
private fun verseNumberBaseDp(scale: Float) = VERSE_NUMBER_FONT_BASE * scale

private data class ChapterMetrics(
    val maxWidth: Dp,
    val titleFont: TextUnit,
    val bodyFont: TextUnit,
    val verseNumberFont: TextUnit,
    val lineHeight: TextUnit,
    val verseGap: Dp,
    val titleBottom: Dp,
    val gutterWidth: Dp,
    val numberGap: Dp,
)

/**
 * Horizontal screen margins — fixed, not affected by zoom. The top and bottom
 * margins live inside the scrollable Column (see [contentTopPadding] /
 * [contentBottomPadding]) so that content scrolls edge-to-edge rather than
 * being trapped in a fixed band.
 */
private val screenMargin = PaddingValues(
    start = 0.dp,
    end = 24.dp,
)

/** Initial top margin above the chapter title (list content padding). */
private val contentTopPadding = 24.dp

/** Base bottom margin under the last verse; the nav-bar inset is added on top. */
private val contentBottomPadding = 24.dp

/** Digits the verse-number gutter must accommodate without wrapping. */
private const val GUTTER_DIGITS = 3

/** Baseline (un-zoomed) size of the verse-number font, in dp-equivalent steps. */
private const val VERSE_NUMBER_FONT_BASE = 10f

/** Width of a single digit as a multiple of the verse-number font size. */
private const val DIGIT_WIDTH_FACTOR = 0.75f

/** Spacing between the verse number and the verse body, as a multiple of the verse-number font size. */
private const val NUMBER_GAP_FACTOR = 0.6f

/** Width of the tap-to-focus accent bar (CSS `border-left-width: 2px`), fixed. */
private val FOCUS_BAR_WIDTH = 2.dp

/** Supported pinch-to-zoom range, as a percentage (mirrors ReadingPinchToZoomListener). */
internal const val MIN_ZOOM_LEVEL = 100
internal const val MAX_ZOOM_LEVEL = 700

/** Stable key for the "Ajouter un signet" context-menu entry. */
private val AddBookmarkKey = Any()
private val AnnotateBookmarkKey = Any()
private val DeleteBookmarkKey = Any()

/**
 * Upper bound on how long the one-shot bookmark restore polls while re-applying
 * the selection, until the selectables have registered with the selection
 * manager (`select` silently no-ops before that).
 */
private val EDIT_RESTORE_TIMEOUT_MS = 1500.milliseconds

/**
 * Maximum number of frames the restore polls while re-applying the selection
 * until the selectables have registered with the selection manager.
 */
private const val EDIT_RESTORE_POLL_ATTEMPTS = 10

/** Suspends until the next frame with at least one Compose dispatch applied. */
private suspend fun awaitFrame() {
    withFrameNanos { }
}

// ─── Preview ─────────────────────────────────────────────────────────────────

/** A couple of sample bookmarks (verse-relative offsets), used only in previews. */
private val sampleBookmarks = listOf(
    // Verse 1, from its start (offset 0) to a mid-verse offset (offset 30).
    BibleBookmark(
        id = "preview-1",
        bookRef = "Gn",
        chapterRef = "1",
        startVerse = 1,
        startOffset = 0,
        endVerse = 1,
        endOffset = 30,
        exact = "Au commencement, Dieu créa le ciel",
        colorKey = "yellow",
    ),
    // Verse 2, a mid-verse range (offsets 8..60).
    BibleBookmark(
        id = "preview-2",
        bookRef = "Gn",
        chapterRef = "1",
        startVerse = 2,
        startOffset = 8,
        endVerse = 2,
        endOffset = 60,
        exact = "informe et vide, les ténèbres étaient au-dessus",
        colorKey = "orange",
    ),
)

/** The text of Genesis 1, used only to preview the chapter screen. */
private val genesis1Verses = listOf(
    ChapterVerse("1", "Au commencement, Dieu créa le ciel et la terre."),
    ChapterVerse("2", "La terre était informe et vide, les ténèbres étaient au-dessus de l’abîme et le souffle de Dieu planait au-dessus des eaux."),
    ChapterVerse("3", "Dieu dit : « Que la lumière soit. » Et la lumière fut."),
    ChapterVerse("4", "Dieu vit que la lumière était bonne, et Dieu sépara la lumière des ténèbres."),
    ChapterVerse("5", "Dieu appela la lumière « jour », il appela les ténèbres « nuit ». Il y eut un soir, il y eut un matin : premier jour."),
    ChapterVerse("6", "Et Dieu dit : « Qu’il y ait un firmament au milieu des eaux, et qu’il sépare les eaux des eaux. »"),
    ChapterVerse("7", "Dieu fit le firmament, il sépara les eaux qui sont au-dessous du firmament et les eaux qui sont au-dessus. Et ce fut ainsi."),
    ChapterVerse("8", "Dieu appela le firmament « ciel ». Il y eut un soir, il y eut un matin : deuxième jour."),
    ChapterVerse("9", "Et Dieu dit : « Que les eaux qui sont au-dessous du ciel se rassemblent en un seul lieu, et que paraisse la terre ferme. » Et ce fut ainsi."),
    ChapterVerse("10", "Dieu appela la terre ferme « terre », et il appela la masse des eaux « mer ». Dieu vit que cela était bon."),
    ChapterVerse("11", "Dieu dit : « Que la terre produise l’herbe, la plante qui porte sa semence, et que, sur la terre, l’arbre à fruit donne, selon son espèce, le fruit qui porte sa semence. » Et ce fut ainsi."),
    ChapterVerse("12", "La terre produisit l’herbe, la plante qui porte sa semence, selon son espèce, et l’arbre qui donne, selon son espèce, le fruit qui porte sa semence. Dieu vit que cela était bon."),
    ChapterVerse("13", "Il y eut un soir, il y eut un matin : troisième jour."),
    ChapterVerse("14", "Et Dieu dit : « Qu’il y ait des luminaires au firmament du ciel, pour séparer le jour de la nuit ; qu’ils servent de signes pour marquer les fêtes, les jours et les années ;"),
    ChapterVerse("15", "qu’ils éclairent sur la terre. » Et ce fut ainsi."),
    ChapterVerse("16", "Dieu fit les deux grands luminaires : le grand luminaire pour gouverner le jour, et le petit luminaire pour gouverner la nuit ; il fit aussi les étoiles."),
    ChapterVerse("17", "Dieu les plaça au firmament du ciel, pour éclairer la terre,"),
    ChapterVerse("18", "pour présider au jour et à la nuit, et pour séparer la lumière des ténèbres. Dieu vit que cela était bon."),
    ChapterVerse("19", "Il y eut un soir, il y eut un matin : quatrième jour."),
    ChapterVerse("20", "Et Dieu dit : « Que les eaux produisent de la vie des êtres vivants ; que des oiseaux volent au-dessus de la terre, sous le firmament du ciel. »"),
)

@Preview(showBackground = true, device = "id:pixel_8")
@Composable
fun BibleChapterScreenLightPreview() {
    BibleChapterScreen(
        chapter = ChapterContent(title = "Chapitre 1", verses = genesis1Verses),
        zoomLevel = 100,
        nightMode = false,
        initialFocusedVerse = 2, // verse 3
        bookmarks = sampleBookmarks,
    )
}

@Preview(showBackground = true, name = "Dark", device = "id:pixel_8")
@Composable
fun BibleChapterScreenDarkPreview() {
    BibleChapterScreen(
        chapter = ChapterContent(title = "Chapitre 1", verses = genesis1Verses),
        zoomLevel = 100,
        nightMode = true,
        initialFocusedVerse = 2, // verse 3
        bookmarks = sampleBookmarks,
    )
}

@Preview(showBackground = true, name = "Zoom 130", device = "id:pixel_8")
@Composable
fun BibleChapterScreenZoomPreview() {
    BibleChapterScreen(
        chapter = ChapterContent(title = "Chapitre 1", verses = genesis1Verses),
        zoomLevel = 130,
        nightMode = aelfIsDarkTheme(),
        initialFocusedVerse = 2, // verse 3
    )
}
