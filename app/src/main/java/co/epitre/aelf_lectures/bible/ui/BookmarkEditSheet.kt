package co.epitre.aelf_lectures.bible.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Button
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import co.epitre.aelf_lectures.R
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmark
import co.epitre.aelf_lectures.bible.data.bookmark.BibleBookmarkColor

/**
 * Bottom sheet for editing a bookmark's color, title, and note.
 * Shared by the bookmarks list and the chapter screen's edit-mode context menu.
 * On save, calls [onSave] with the updated [BibleBookmark] (preserving
 * the original range/text fields; only colorKey, title, and note change).
 */
@Composable
internal fun BookmarkEditSheet(
    bookmark: BibleBookmark,
    onLiveChange: (BibleBookmark) -> Unit,
    onSave: (BibleBookmark) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = aelfIsDarkTheme()
    val accentColor = if (isDark) colorResource(R.color.dark_aelf_accent) else colorResource(R.color.light_aelf_accent)
    val textColor = MaterialTheme.colorScheme.onSurface
    val dividerColor = MaterialTheme.colorScheme.outlineVariant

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
                    val swatchColor = if (isSelected) baseColor else baseColor.copy(alpha = 0.6f)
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
                // Container is the aelf accent; label is the contrasting
                // lecture background of the current mode, as elsewhere.
                Button(
                    onClick = { onSave(buildUpdated()) },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = if (isDark) colorResource(R.color.dark_aelf_lecture_background)
                        else colorResource(R.color.light_aelf_lecture_background)
                    )
                ) {
                    Text(text = "Enregistrer", fontSize = 16.sp)
                }
            }
        }
    }
}

internal fun hexToComposeColor(hex: String): Color {
    val rgb = hex.removePrefix("#").toLong(16)
    return if (rgb in 0L..0xFFFFFFL) Color(0xFF000000L or rgb) else Color.Yellow
}

private fun sampleBookmark(): BibleBookmark = BibleBookmark(
    id = "preview-edit",
    bookRef = "Gn",
    chapterRef = "1",
    startVerse = 1,
    startOffset = 0,
    endOffset = 120,
    endVerse = 1,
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
    MaterialTheme {
        BookmarkEditSheet(
            bookmark = sampleBookmark(),
            onLiveChange = { },
            onSave = { },
            onCancel = { },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Preview(showBackground = true, name = "Edit Sheet (Dark)", device = "id:pixel_8")
@Composable
private fun BookmarkEditSheetDarkPreview() {
    // The sheet picks the dark aelf accent via aelfIsDarkTheme().
    MaterialTheme(colorScheme = darkColorScheme()) {
        BookmarkEditSheet(
            bookmark = sampleBookmark(),
            onLiveChange = { },
            onSave = { },
            onCancel = { },
            modifier = Modifier.fillMaxSize()
        )
    }
}