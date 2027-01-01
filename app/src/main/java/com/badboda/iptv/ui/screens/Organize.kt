package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.buttonFocusRing
import com.badboda.iptv.ui.theme.tvFocusRing
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import com.badboda.iptv.ui.theme.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.badboda.iptv.R
import com.badboda.iptv.data.ContentKind
import com.badboda.iptv.data.FavoriteOrder
import com.badboda.iptv.data.HiddenCategories
import com.badboda.iptv.data.Library

/** Tick the categories to show in this section; untick to hide them (for the profile in use). */
@Composable
internal fun HideCategoriesDialog(tab: Tab, fullLibrary: Library?, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val kind = when (tab) {
        Tab.LIVE -> ContentKind.LIVE
        Tab.MOVIES -> ContentKind.MOVIE
        Tab.SERIES -> ContentKind.SERIES
        else -> { onDismiss(); return }
    }
    val items = when (kind) {
        ContentKind.LIVE -> fullLibrary?.live
        ContentKind.MOVIE -> fullLibrary?.movies
        ContentKind.SERIES -> fullLibrary?.series
    }.orEmpty()
    val groups = remember(items) { items.groupingBy { it.group }.eachCount().toList() }
    val version = HiddenCategories.version.intValue
    val hidden = remember(version) { HiddenCategories.all(context) }
    val other = stringResource(R.string.other)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.categories_manage)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.categories_manage_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(Modifier.heightIn(max = 420.dp).padding(top = 8.dp)) {
                    items(groups, key = { it.first }) { (g, n) ->
                        val shown = (kind.name + "|" + g) !in hidden
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { HiddenCategories.setHidden(context, kind, g, shown) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = shown, onCheckedChange = { HiddenCategories.setHidden(context, kind, g, !it) })
                            Text(
                                g.ifBlank { other },
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                n.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 8.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}

/** Newest / oldest / A–Z / by type, for the Favorites section. */
@Composable
internal fun FavoriteSortChips(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val version = FavoriteOrder.version.intValue
    val mode = remember(version) { FavoriteOrder.mode(context) }
    LazyRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(
            listOf(
                FavoriteOrder.Mode.NEWEST to R.string.sort_newest,
                FavoriteOrder.Mode.OLDEST to R.string.sort_oldest,
                FavoriteOrder.Mode.NAME to R.string.sort_name,
                FavoriteOrder.Mode.TYPE to R.string.sort_type,
            ),
        ) { (m, label) ->
            FilterChip(
                    modifier = Modifier.buttonFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                selected = mode == m,
                onClick = { FavoriteOrder.setMode(context, m) },
                label = { Text(stringResource(label)) },
            )
        }
    }
}
