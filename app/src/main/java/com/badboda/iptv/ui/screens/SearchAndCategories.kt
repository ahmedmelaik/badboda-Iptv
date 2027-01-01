package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.buttonFocusRing
import com.badboda.iptv.ui.theme.tvFocusRing
import com.badboda.iptv.ui.theme.softCard
import com.badboda.iptv.ui.theme.appBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import com.badboda.iptv.ui.theme.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.badboda.iptv.ui.theme.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.badboda.iptv.R
import com.badboda.iptv.ui.TvTextField
import com.badboda.iptv.data.ContentKind
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.Library
import com.badboda.iptv.ui.UiState

/** Big title + "Category ⌄" field + per-section search box (phone layout). */
@Composable
fun SectionHeader(
    title: String,
    total: Int,
    category: String?,
    showCategory: Boolean,
    onPickCategory: () -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    shown: Int,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                modifier = Modifier.weight(1f, fill = false),
            )
            Text(
                stringResource(R.string.in_catalogue_fmt, total),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp),
            )
        }
        if (showCategory) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .softCard(shape, 18.dp)
                    .clickable(onClick = onPickCategory)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.category),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    category?.ifBlank { stringResource(R.string.other) } ?: stringResource(R.string.all_categories),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                Icon(Icons.Filled.ArrowDropDown, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TvTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) },
            trailingIcon = if (query.isNotEmpty()) {
                { IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, stringResource(R.string.close)) } }
            } else {
                null
            },
            placeholder = { Text(stringResource(R.string.search_in_fmt, title)) },
            shape = shape,
            modifier = Modifier.fillMaxWidth(),
            live = true,
        )
        if (query.isNotBlank() || category != null) {
            Text(
                stringResource(R.string.shown_of_fmt, shown, total),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

private enum class CatOrder { SOURCE, AZ, ZA }

/** "Choose a category" dialog with its own search and sort. */
@Composable
fun CategoryPickerDialog(
    categories: List<String>,
    counts: Map<String, Int>,
    total: Int,
    selected: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
    onManage: (() -> Unit)? = null,
) {
    var filter by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(CatOrder.SOURCE) }
    val other = stringResource(R.string.other)
    val list = remember(categories, filter, order) {
        val f = categories.filter { filter.isBlank() || it.contains(filter.trim(), ignoreCase = true) }
        when (order) {
            CatOrder.SOURCE -> f
            CatOrder.AZ -> f.sortedBy { it.lowercase() }
            CatOrder.ZA -> f.sortedByDescending { it.lowercase() }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp).imePadding(),
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.choose_category),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
                    if (onManage != null) {
                        androidx.compose.material3.TextButton(onClick = onManage) {
                            Text(stringResource(R.string.categories_hide_short))
                        }
                    }
                }
                TvTextField(
                    value = filter,
                    onValueChange = { filter = it },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text(stringResource(R.string.search_categories)) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                    live = true,
                )
                val labels = listOf(
                    CatOrder.SOURCE to stringResource(R.string.source_order),
                    CatOrder.AZ to "A-Z",
                    CatOrder.ZA to "Z-A",
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    labels.forEachIndexed { i, (o, label) ->
                        SegmentedButton(
                            selected = order == o,
                            onClick = { order = o },
                            shape = SegmentedButtonDefaults.itemShape(i, labels.size),
                            icon = {},
                        ) { Text(label, maxLines = 1) }
                    }
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp)) {
                    if (filter.isBlank()) {
                        item { CategoryLine(stringResource(R.string.all_categories), total, selected == null) { onSelect(null) } }
                    }
                    items(list) { c ->
                        CategoryLine(c.ifBlank { other }, counts[c] ?: 0, selected == c) { onSelect(c) }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryLine(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .softCard(
                RoundedCornerShape(12.dp),
                12.dp,
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else null,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            count.toString(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Full-screen search over everything, opened from the center search button. */
@Composable
fun GlobalSearchOverlay(
    lib: Library?,
    query: String,
    onQuery: (String) -> Unit,
    onClose: () -> Unit,
    state: UiState,
    onPlay: (List<Item>, Int) -> Unit,
    onLongPress: (Item) -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf<ContentKind?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // Search when the typing pauses, off the UI thread: a big playlist has 100k+ names.
    val settledQuery = com.badboda.iptv.ui.rememberDebounced(query)
    val results by androidx.compose.runtime.produceState(emptyList<Item>(), lib, settledQuery, kind) {
        val q = settledQuery.trim()
        value = if (q.length < 2 || lib == null) {
            emptyList()
        } else {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                sequenceOf(lib.live, lib.movies, lib.series).flatten()
                    .filter { (kind == null || it.kind == kind) && it.name.contains(q, ignoreCase = true) }
                    .take(500)
                    .toList()
            }
        }
    }
    Surface(color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.fillMaxSize().appBackground()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                }
                TvTextField(
                    value = query,
                    onValueChange = onQuery,
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        { IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, stringResource(R.string.close)) } }
                    } else {
                        null
                    },
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                    live = true,
                )
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val kinds = listOf(
                    null to R.string.all,
                    ContentKind.LIVE to R.string.tab_live,
                    ContentKind.MOVIE to R.string.tab_movies,
                    ContentKind.SERIES to R.string.tab_series,
                )
                items(kinds) { (k, label) ->
                    FilterChip(
                    modifier = Modifier.buttonFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)), selected = kind == k, onClick = { kind = k }, label = { Text(stringResource(label)) })
                }
            }
            if (query.trim().length < 2) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.search_hint),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                ContentArea(results, Tab.HOME, false, state, onPlay, onLongPress, Modifier.weight(1f).imePadding())
            }
        }
    }
}
