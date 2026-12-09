package co.epitre.aelf_lectures.bible.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.epitre.aelf_lectures.R
import co.epitre.aelf_lectures.bible.BibleBookFilterSheet
import co.epitre.aelf_lectures.bible.BibleTreeRepository
import co.epitre.aelf_lectures.bible.computeFilterResult
import co.epitre.aelf_lectures.bible.data.bible.BibleBookList
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmark
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmarkColor
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmarkRepository
import co.epitre.aelf_lectures.bible.data.bookmark.MockBibleBookmarkRepository
import co.epitre.aelf_lectures.bible.data.bookmark.SortOrder
import kotlinx.coroutines.launch
import java.net.URLEncoder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BibleBookmarksScreen(
    onItemClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    repository: BibleBookmarkRepository? = null
) {
    val context = LocalContext.current
    val actualRepository = repository ?: remember(context) { BibleBookmarkRepository.getInstance(context) }
    val tree = remember { BibleTreeRepository.getTree() }

    var sortOrder by remember { mutableStateOf(SortOrder.BIBLE_ORDER) }
    var selectedParts by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedSections by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedBooks by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isFilterSheetVisible by remember { mutableStateOf(false) }
    var editingBookmark by remember { mutableStateOf<BibleBookmark?>(null) }

    var bookmarks by remember { mutableStateOf(actualRepository.getAllBookmarks(sortOrder)) }

    DisposableEffect(actualRepository, sortOrder) {
        val listener = object : BibleBookmarkRepository.OnBookmarkChangeListener {
            override fun onBookmarksChanged() {
                bookmarks = actualRepository.getAllBookmarks(sortOrder)
            }
        }
        actualRepository.registerListener(listener)
        bookmarks = actualRepository.getAllBookmarks(sortOrder)
        onDispose {
            actualRepository.unregisterListener(listener)
        }
    }

    val (filterLabel, calculatedFilter) = remember(tree, selectedParts, selectedSections, selectedBooks) {
        computeFilterResult(tree, selectedParts, selectedSections, selectedBooks)
    }

    val filteredBookmarks = remember(bookmarks, calculatedFilter) {
        if (calculatedFilter == null || calculatedFilter.isEmpty()) {
            bookmarks
        } else {
            bookmarks.filter { bm -> calculatedFilter.contains(bm.bookRef) }
        }
    }

    val bgColor = if (isSystemInDarkTheme()) colorResource(R.color.dark_aelf_lecture_background) else colorResource(R.color.light_aelf_lecture_background)
    val dividerColor = if (isSystemInDarkTheme()) Color(0xFF3B3C42) else colorResource(R.color.light_aelf_lecture_background_darker)
    val accentColor = if (isSystemInDarkTheme()) colorResource(R.color.dark_aelf_accent) else colorResource(R.color.light_aelf_accent)

    val rippleConfiguration = RippleConfiguration(
        color = accentColor,
        rippleAlpha = RippleAlpha(.20f, .20f, .20f, .20f)
    )

    CompositionLocalProvider(LocalRippleConfiguration provides rippleConfiguration) {
        Surface(color = bgColor, modifier = modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize()) {
                Crossfade(
                    targetState = bookmarks.isEmpty(),
                    animationSpec = tween(durationMillis = 300),
                    label = "bookmarksEmptyCrossfade",
                    modifier = Modifier.fillMaxSize()
                ) { isEmpty ->
                    if (isEmpty) {
                        BookmarksHint()
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            BookmarkHeader(
                                filterLabel = filterLabel,
                                sortOrder = sortOrder,
                                onOpenFilter = { isFilterSheetVisible = true },
                                onSortChanged = { sortOrder = it }
                            )

                            HorizontalDivider(color = dividerColor, thickness = 1.dp)

                            BookmarksList(
                                bookmarks = filteredBookmarks,
                                onItemClick = onItemClick,
                                onDelete = { actualRepository.deleteBookmark(it.id) },
                                onEdit = { editingBookmark = it }
                            )
                        }
                    }
                }

                if (isFilterSheetVisible) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    val scope = rememberCoroutineScope()

                    ModalBottomSheet(
                        onDismissRequest = { isFilterSheetVisible = false },
                        sheetState = sheetState,
                        containerColor = bgColor,
                        scrimColor = Color.Black.copy(alpha = 0.5f),
                        dragHandle = { }
                    ) {
                        BibleBookFilterSheet(
                            tree = tree,
                            selectedParts = selectedParts,
                            selectedSections = selectedSections,
                            selectedBooks = selectedBooks,
                            onSelectedPartsChange = { selectedParts = it },
                            onSelectedSectionsChange = { selectedSections = it },
                            onSelectedBooksChange = { selectedBooks = it },
                            onDismiss = {
                                scope.launch { sheetState.hide() }.invokeOnCompletion {
                                    isFilterSheetVisible = false
                                }
                            }
                        )
                    }
                }

                editingBookmark?.let { bookmark ->
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    val scope = rememberCoroutineScope()

                    ModalBottomSheet(
                        onDismissRequest = {
                            // Revert: discard in-memory edits by reloading from the repository.
                            bookmarks = actualRepository.getAllBookmarks(sortOrder)
                            editingBookmark = null
                        },
                        sheetState = sheetState,
                        containerColor = bgColor,
                        scrimColor = Color.Black.copy(alpha = 0.5f),
                        dragHandle = { }
                    ) {
                        BookmarkEditSheet(
                            bookmark = bookmark,
                            onLiveChange = { updated ->
                                bookmarks = bookmarks.map { if (it.id == updated.id) updated else it }
                            },
                            onSave = { updated ->
                                actualRepository.saveBookmark(updated)
                                scope.launch { sheetState.hide() }.invokeOnCompletion {
                                    editingBookmark = null
                                }
                            },
                            onCancel = {
                                // Revert: discard in-memory edits.
                                bookmarks = actualRepository.getAllBookmarks(sortOrder)
                                scope.launch { sheetState.hide() }.invokeOnCompletion {
                                    editingBookmark = null
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarkHeader(
    filterLabel: String,
    sortOrder: SortOrder,
    onOpenFilter: () -> Unit,
    onSortChanged: (SortOrder) -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = if (isSystemInDarkTheme()) colorResource(R.color.dark_aelf_accent) else colorResource(R.color.light_aelf_accent)
    val lectureBgColor = if (isSystemInDarkTheme()) colorResource(R.color.dark_aelf_lecture_background) else colorResource(R.color.light_aelf_lecture_background)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            onClick = onOpenFilter,
            modifier = Modifier
                .width(320.dp)
                .height(32.dp),
            shape = RectangleShape,
            color = lectureBgColor,
            border = BorderStroke(1.dp, accentColor)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Text(
                    text = filterLabel,
                    color = accentColor,
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }

        BookmarkSortBar(
            sortOrder = sortOrder,
            onSortChanged = onSortChanged
        )
    }
}

@Composable
private fun BookmarkSortBar(
    sortOrder: SortOrder,
    onSortChanged: (SortOrder) -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColor = if (isSystemInDarkTheme()) colorResource(R.color.dark_aelf_accent) else colorResource(R.color.light_aelf_accent)
    val lectureBgColor = if (isSystemInDarkTheme()) colorResource(R.color.dark_aelf_lecture_background) else colorResource(R.color.light_aelf_lecture_background)

    val isBibleOrder = sortOrder == SortOrder.BIBLE_ORDER
    val indicatorOffset by animateDpAsState(
        targetValue = if (isBibleOrder) 0.dp else 160.dp,
        animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
        label = "bookmarkSortIndicatorOffset"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .width(320.dp)
                .height(32.dp),
            shape = RectangleShape,
            color = lectureBgColor,
            border = BorderStroke(1.dp, accentColor)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(160.dp)
                        .height(32.dp)
                        .background(accentColor)
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .width(1.dp)
                        .height(32.dp)
                        .background(accentColor)
                )

                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(160.dp)
                            .height(32.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSortChanged(SortOrder.BIBLE_ORDER) }
                            )
                    ) {
                        Text(
                            text = "Ordre Biblique",
                            color = if (isBibleOrder) lectureBgColor else accentColor,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(160.dp)
                            .height(32.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSortChanged(SortOrder.CREATION_DATE) }
                            )
                    ) {
                        Text(
                            text = "Date de création",
                            color = if (!isBibleOrder) lectureBgColor else accentColor,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BookmarksList(
    bookmarks: List<BibleBookmark>,
    onItemClick: (String) -> Unit,
    onDelete: (BibleBookmark) -> Unit,
    onEdit: (BibleBookmark) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dividerColor = if (isSystemInDarkTheme()) Color(0xFF3B3C42) else colorResource(R.color.light_aelf_lecture_background_darker)

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            bottom = 8.dp + bottomInset
        )
    ) {
        items(
            items = bookmarks,
            key = { it.id }
        ) { bookmark ->
            Column(
                modifier = Modifier.animateItem()
            ) {
                BookmarkItem(
                    bookmark = bookmark,
                    onEdit = { onEdit(bookmark) },
                    onClick = {
                        val link = "https://www.aelf.org/bible/${bookmark.bookRef}/${bookmark.chapterRef}?bookmark=${URLEncoder.encode(bookmark.id, "UTF-8")}"
                        onItemClick(link)
                    },
                    onDelete = { onDelete(bookmark) }
                )
                HorizontalDivider(color = dividerColor, thickness = 1.dp)
            }
        }
    }
}

@Composable
private fun BookmarksHint(
    modifier: Modifier = Modifier,
) {
    val textColor = if (isSystemInDarkTheme()) colorResource(R.color.dark_aelf_lecture_text) else colorResource(R.color.light_aelf_lecture_text)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val targetCenterY = constraints.maxHeight / 3f
                    val y = (targetCenterY - placeable.height / 2f)
                        .toInt()
                        .coerceAtLeast(0)
                    layout(placeable.width, placeable.height) {
                        placeable.placeRelative(0, y)
                    }
                }
        ) {
            Text(
                text = "Aucun signet... pour le moment \uD83D\uDE07",
                color = textColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Pour créer votre premier signet:",
                color = textColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "" +
                        " 1. Ouvrez la Bible\n" +
                        " 2. Sélectionnez un passage\n" +
                        " 3. Cliquez sur « Ajouter un signet »\n",
                color = textColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
            )
        }
    }
}

@Composable
private fun BookmarkItem(
    bookmark: BibleBookmark,
    onEdit: () -> Unit,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lectureBgColor = if (isSystemInDarkTheme()) colorResource(R.color.dark_aelf_lecture_background) else colorResource(R.color.light_aelf_lecture_background)
    val accentColor = if (isSystemInDarkTheme()) colorResource(R.color.dark_aelf_accent) else colorResource(R.color.light_aelf_accent)
    val textColor = if (isSystemInDarkTheme()) colorResource(R.color.dark_aelf_lecture_text) else colorResource(R.color.light_aelf_lecture_text)
    val mutedTextColor = (if (isSystemInDarkTheme()) colorResource(R.color.dark_aelf_lecture_text) else colorResource(R.color.light_aelf_lecture_text)).copy(alpha = 0.7f)

    val bookEntry = BibleBookList.getInstance().findBookEntry(bookmark.bookRef)
    val bookName = bookEntry?.bookName ?: bookmark.bookRef
    val chapterObj = try {
        bookEntry?.chapters?.find { it.chapterRef.equals(bookmark.chapterRef, ignoreCase = true) }
    } catch (_: Exception) {
        null
    }
    val chapterName = chapterObj?.chapterName ?: "Chapitre ${bookmark.chapterRef}"

    // Custom title (when set) replaces the computed "bookName, chapterName"
    val title = bookmark.title.ifBlank { "$bookName, $chapterName" }

    val reference = buildString {
        append("${bookmark.bookRef} ${bookmark.chapterRef}")
        if (bookmark.startVerse > 0) {
            val end = if (bookmark.endVerse > bookmark.startVerse) bookmark.endVerse else bookmark.startVerse
            if (bookmark.startVerse == end) {
                append(", ${bookmark.startVerse}")
            } else {
                append(", ${bookmark.startVerse}-$end")
            }
        } else if (bookmark.endVerse > 0) {
            append(", 1-${bookmark.endVerse}")
        }
    }

    val isDark = isSystemInDarkTheme()
    val sanitizedText = sanitizeText(bookmark.exact)
    val bookmarkTint = remember(bookmark.colorKey, isDark) {
        hexToComposeColor(BibleBookmarkColor.fromKey(bookmark.colorKey).iconHex(isDark))
    }

    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        color = lectureBgColor,
    ) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 16.dp)
        ) {
            // Title row: bookmark icon + title + 3-dot menu on the right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bookmark,
                        contentDescription = null,
                        tint = bookmarkTint,
                        // Nudge left so the glyph's visual edge aligns with the reference/quote below
                        modifier = Modifier
                            .size(18.dp)
                            .offset(x = (-2).dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = title,
                        color = accentColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier
                            .size(24.dp)
                            .offset(x = (4).dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Actions",
                            tint = textColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        BookmarkMenuAction("Éditer") {
                            menuExpanded = false
                            onEdit()
                        }
                        BookmarkMenuAction("Supprimer") {
                            menuExpanded = false
                            onDelete()
                        }
                    }
                }
            }

            // Reference row
            Text(
                text = reference,
                color = textColor,
                fontSize = 12.sp,
                modifier = Modifier.padding(top = 2.dp)
            )

            if (sanitizedText.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = sanitizedText,
                    color = textColor,
                    fontSize = 14.sp
                )
            }

            // Optional note below the passage: italic, muted
            if (bookmark.note.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = bookmark.note,
                    color = mutedTextColor,
                    fontSize = 13.sp,
                    fontStyle = FontStyle.Italic,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun BookmarkMenuAction(label: String, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick
    )
}

/**
 * Bottom sheet for editing a bookmark's color, title, and note.
 * On save, calls [onSave] with the updated [BibleBookmark] (preserving
 * the original range/text fields; only colorKey, title, and note change).
 */
@Composable
private fun BookmarkEditSheet(
    bookmark: BibleBookmark,
    onLiveChange: (BibleBookmark) -> Unit,
    onSave: (BibleBookmark) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val bgColor = if (isDark) colorResource(R.color.dark_aelf_lecture_background) else colorResource(R.color.light_aelf_lecture_background)
    val accentColor = if (isDark) colorResource(R.color.dark_aelf_accent) else colorResource(R.color.light_aelf_accent)
    val textColor = if (isDark) colorResource(R.color.dark_aelf_lecture_text) else colorResource(R.color.light_aelf_lecture_text)
    val dividerColor = if (isDark) Color(0xFF3B3C42) else colorResource(R.color.light_aelf_lecture_background_darker)

    // Pre-fill from the bookmark's current values
    var selectedColorKey by remember { mutableStateOf(bookmark.colorKey) }
    var titleText by remember { mutableStateOf(bookmark.title) }
    var noteText by remember { mutableStateOf(bookmark.note) }

    fun buildUpdated(): BibleBookmark = bookmark.copy(
        colorKey = selectedColorKey,
        title = titleText.trim(),
        note = noteText.trim(),
        updatedAt = System.currentTimeMillis()
    )

    // Live preview: reflect color/title/note edits in the list as the user changes them.
    LaunchedEffect(selectedColorKey, titleText, noteText) {
        onLiveChange(buildUpdated())
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
    ) {
        // ── Title bar ──
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onSave(buildUpdated()) }) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Fermer",
                    tint = textColor
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Éditer le signet",
                color = textColor,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
        }

        HorizontalDivider(color = dividerColor, thickness = 1.dp)

        // ── Scrollable content ──
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            // ── Color picker ──
            Text(
                text = "Couleur",
                color = textColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                BibleBookmarkColor.ALL.forEach { c ->
                    val isSelected = c.key == selectedColorKey
                    val baseColor = hexToComposeColor(c.iconHex(isDark))
                    val swatchColor = if (isSelected) baseColor else baseColor.copy(alpha = 0.35f)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(swatchColor, CircleShape)
                            .then(
                                if (isSelected) Modifier.border(
                                    width = 3.dp,
                                    color = textColor,
                                    shape = CircleShape
                                ) else Modifier
                            )
                            .clickable { selectedColorKey = c.key }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider(color = dividerColor, thickness = 1.dp)
            Spacer(modifier = Modifier.height(24.dp))

            // ── Title field ──
            Text(
                text = "Titre",
                color = textColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = titleText,
                onValueChange = { titleText = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    keyboardType = KeyboardType.Text,
                ),
                placeholder = { Text("Laisser vide pour le titre automatique", color = textColor.copy(alpha = 0.5f)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = dividerColor,
                    cursorColor = accentColor
                )
            )

            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider(color = dividerColor, thickness = 1.dp)
            Spacer(modifier = Modifier.height(24.dp))

            // ── Note field ──
            Text(
                text = "Note",
                color = textColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    keyboardType = KeyboardType.LongMessage,
                ),
                placeholder = { Text("Note personnelle…", color = textColor.copy(alpha = 0.5f)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = dividerColor,
                    cursorColor = accentColor
                )
            )

            Spacer(modifier = Modifier.height(32.dp))

            // ── Action buttons ──
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = textColor)
                ) {
                    Text(text = "Annuler", fontSize = 16.sp)
                }
                Button(
                    onClick = { onSave(buildUpdated()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = bgColor)
                ) {
                    Text(text = "Enregistrer", fontSize = 16.sp)
                }
            }
        }
    }
}

private fun sanitizeText(text: String): String {
    return text.replace(Regex("""[\r\n]+"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim()
}

private fun hexToComposeColor(hex: String): Color {
    val rgb = hex.removePrefix("#").toLong(16)
    return if (rgb in 0L..0xFFFFFFL) Color(0xFF000000L or rgb) else Color.Yellow
}

@Preview(showBackground = true, device = "id:pixel_8")
@Composable
private fun BibleBookmarksScreenPreview() {
    BibleBookmarksScreen(
        onItemClick = {},
        repository = MockBibleBookmarkRepository()
    )
}

@Preview(showBackground = true, name = "Light: icons + highlights", device = "id:pixel_8")
@Composable
private fun BookmarkContrastLightPreview() {
    BookmarkContrastPreview(false)
}

@Preview(showBackground = true, name = "Dark: icons + highlights", device = "id:pixel_8")
@Composable
private fun BookmarkContrastDarkPreview() {
    BookmarkContrastPreview(true)
}

/**
 * Diagnostic preview: renders every bookmark color as an icon and a highlight
 * swatch, in the requested theme, so the tint and highlight contrast can be
 * judged visually.
 */
@Composable
private fun BookmarkContrastPreview(isDark: Boolean) {
    val bg = if (isDark) Color(0xFF1D1E23) else Color(0xFFEFE3CE)
    val text = if (isDark) Color(0xFFF8F7FA) else Color(0xFF5D451A)
    Surface(color = bg, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(if (isDark) "DARK" else "LIGHT", color = text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            BibleBookmarkColor.ALL.forEach { c ->
                val iconColor = hexToComposeColor(c.iconHex(isDark))
                val hlColor = hexToComposeColor(c.highlightHex(isDark))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bookmark,
                        contentDescription = null,
                        tint = iconColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(c.label, color = text, fontSize = 13.sp, modifier = Modifier.width(72.dp))
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .background(hlColor, RectangleShape)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Au commencement était la Parole…", color = text, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

private fun sampleBookmark(): BibleBookmark = BibleBookmark(
    id = "preview-edit",
    bookRef = "Gn",
    chapterRef = "1",
    startVerse = 1,
    startOffset = 0,
    endVerse = 1,
    endOffset = 120,
    exact = "Au commencement, Dieu créa le ciel et la terre.",
    colorKey = "yellow",
    title = "Création du monde",
    note = "Passage fondateur du récit biblique.",
    createdAt = System.currentTimeMillis(),
    updatedAt = System.currentTimeMillis()
)

@Preview(showBackground = true, name = "Edit Sheet (Light)", device = "id:pixel_8")
@Composable
private fun BookmarkEditSheetLightPreview() {
    BookmarkEditSheetPreview(false)
}

@Preview(showBackground = true, name = "Edit Sheet (Dark)", device = "id:pixel_8")
@Composable
private fun BookmarkEditSheetDarkPreview() {
    BookmarkEditSheetPreview(true)
}

@Composable
private fun BookmarkEditSheetPreview(isDark: Boolean) {
    val bgColor = if (isDark) Color(0xFF1D1E23) else Color(0xFFEFE3CE)
    Surface(color = bgColor, modifier = Modifier.fillMaxSize()) {
        BookmarkEditSheet(
            bookmark = sampleBookmark(),
            onLiveChange = { },
            onSave = { },
            onCancel = { },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
