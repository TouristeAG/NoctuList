package com.eventmanager.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.platform.LocalAppLocale
import org.jetbrains.compose.resources.stringResource

@Composable
fun EmojiPickerDialog(
    onDismiss: () -> Unit,
    onEmojiSelected: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.emoji_picker_title)) },
        text = {
            EmojiPickerContent(onEmojiPicked = {
                onEmojiSelected(it)
                onDismiss()
            })
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.cancel))
            }
        }
    )
}

/** Search field, category tabs and emoji grid. The state parameters exist for previews and tests. */
@Composable
internal fun EmojiPickerContent(
    onEmojiPicked: (String) -> Unit,
    initialQuery: String = "",
    initialTab: Int = 0,
    initialVariantsOf: String? = null
) {
    val languageTag = LocalAppLocale.current
    val catalog by produceState<EmojiCatalog?>(null, languageTag) { value = loadEmojiCatalog(languageTag) }
    var query by remember { mutableStateOf(initialQuery) }
    var selectedTab by remember { mutableStateOf(initialTab) }
    val results = remember(query, catalog) { catalog?.search(query).orEmpty() }
    val searching = query.isNotBlank()
    val gridState = rememberLazyGridState()

    LaunchedEffect(selectedTab, searching) { gridState.scrollToItem(0) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text(stringResource(Res.string.emoji_picker_search)) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = stringResource(Res.string.cancel))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        val categories = catalog?.categories.orEmpty()
        if (!searching && categories.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                categories.forEachIndexed { index, category ->
                    EmojiChip(category.icon, selected = index == selectedTab) { selectedTab = index }
                }
            }
        }
        val sections = when {
            searching -> listOf(EmojiSection(null, results))
            else -> categories.getOrNull(selectedTab)?.sections.orEmpty()
        }
        if (!searching) {
            categories.getOrNull(selectedTab)?.let {
                Text(
                    stringResource(it.label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(320.dp)) {
            when {
                catalog == null -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                sections.all { it.emojis.isEmpty() } -> Text(
                    stringResource(Res.string.emoji_picker_no_results),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center)
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 44.dp),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    sections.forEach { section ->
                        section.title?.let { title ->
                            item(key = "title-" + title.key, span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    stringResource(title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                                )
                            }
                        }
                        items(section.emojis, key = { it.emoji }) { entry ->
                            EmojiCell(entry, onEmojiPicked, showVariantsInitially = entry.emoji == initialVariantsOf)
                        }
                    }
                }
            }
        }
    }
}

/**
 * One emoji of the grid. A tap picks it; a long press on an emoji with skin tones
 * opens the six variants above it, like on phone keyboards. The small corner mark shows which ones have variants.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EmojiCell(entry: EmojiEntry, onEmojiPicked: (String) -> Unit, showVariantsInitially: Boolean = false) {
    var showVariants by remember { mutableStateOf(showVariantsInitially) }
    val hasTones = entry.tones.isNotEmpty()
    val markColor = MaterialTheme.colorScheme.onSurfaceVariant
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .combinedClickable(
                onClick = { onEmojiPicked(entry.emoji) },
                onLongClick = if (hasTones) ({ showVariants = true }) else null
            )
            .padding(4.dp)
    ) {
        Text(entry.emoji, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (hasTones) {
            Canvas(Modifier.align(Alignment.BottomEnd).size(5.dp)) {
                drawPath(
                    Path().apply {
                        moveTo(size.width, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close()
                    },
                    markColor
                )
            }
        }
        if (showVariants) {
            val lift = with(LocalDensity.current) { 52.dp.roundToPx() }
            Popup(
                alignment = Alignment.TopCenter,
                offset = IntOffset(0, -lift),
                onDismissRequest = { showVariants = false },
                properties = PopupProperties(focusable = true)
            ) {
                Surface(shape = MaterialTheme.shapes.medium, tonalElevation = 6.dp, shadowElevation = 6.dp) {
                    Row(Modifier.padding(4.dp)) {
                        (listOf(entry.emoji) + entry.tones).forEach { variant ->
                            EmojiChip(variant, selected = false) {
                                showVariants = false
                                onEmojiPicked(variant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmojiChip(text: String, selected: Boolean, size: Dp = 44.dp, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        modifier = Modifier.size(size)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text, style = if (size < 44.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
fun EmojiPickerField(
    emoji: String,
    onEmojiChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            tonalElevation = 2.dp,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.size(56.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text(
                    text = emoji.ifBlank { "🛒" },
                    style = MaterialTheme.typography.headlineMedium
                )
            }
        }
        OutlinedButton(onClick = { showPicker = true }) {
            Text(stringResource(Res.string.emoji_picker_choose))
        }
    }
    if (showPicker) {
        EmojiPickerDialog(
            onDismiss = { showPicker = false },
            onEmojiSelected = onEmojiChange
        )
    }
}
