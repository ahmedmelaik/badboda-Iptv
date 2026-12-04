package com.badboda.iptv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.badboda.iptv.R
import com.badboda.iptv.data.Item
import com.badboda.iptv.data.Person
import com.badboda.iptv.data.PersonInfo
import com.badboda.iptv.ui.Initials
import com.badboda.iptv.ui.MainViewModel
import com.badboda.iptv.ui.theme.appBackground
import kotlin.coroutines.cancellation.CancellationException

/** Actor page: photo, bio, and every movie / series of theirs that is in the user's subscription. */
@Composable
fun PersonScreen(person: Person?, vm: MainViewModel, onBack: () -> Unit, onOpen: (Item) -> Unit) {
    if (person == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    var info by remember(person.id) { mutableStateOf<PersonInfo?>(null) }
    var works by remember(person.id) { mutableStateOf<List<Item>?>(null) }
    LaunchedEffect(person.id) {
        try {
            val (i, w) = vm.personPage(person)
            info = i
            works = w
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            works = emptyList()
        }
    }
    val photo = info?.photo ?: person.photo
    val name = info?.name?.takeIf { it.isNotBlank() } ?: person.name

    LazyVerticalGrid(
        columns = GridCells.Adaptive(118.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().appBackground().statusBarsPadding(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                IconButton(onClick = onBack, modifier = Modifier.padding(top = 8.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(112.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Initials(name)
                        AsyncImage(model = photo, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(name, style = MaterialTheme.typography.headlineSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val role = person.role
                        if (!role.isNullOrBlank()) {
                            Text(
                                stringResource(R.string.as_role_fmt, role),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        val bio = info?.bio
        if (!bio.isNullOrBlank()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.padding(top = 4.dp)) { InfoSection(stringResource(R.string.biography), bio, collapsedLines = 4) }
            }
        }
        val list = works
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                if (list == null) stringResource(R.string.works_in_library)
                else stringResource(R.string.works_in_library_fmt, list.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        when {
            list == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            list.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    stringResource(R.string.works_none),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            else -> items(list, key = { it.id }) { work ->
                PosterTile(work, Modifier.fillMaxWidth()) { onOpen(work) }
            }
        }
    }
}
