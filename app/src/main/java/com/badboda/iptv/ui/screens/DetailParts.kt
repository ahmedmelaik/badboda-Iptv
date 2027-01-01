package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.OutlinedButton
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import com.badboda.iptv.ui.theme.appBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.badboda.iptv.R
import com.badboda.iptv.ui.TvTextField
import com.badboda.iptv.ui.Initials

/** Big picture at the top of a movie / series page, with the poster and title over it. */
@Composable
internal fun DetailHero(
    title: String,
    poster: String?,
    backdrop: String?,
    meta: List<String>,
    genre: String?,
    onBack: () -> Unit,
) {
    val bg = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(270.dp)) {
            AsyncImage(
                model = backdrop ?: poster,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to bg.copy(alpha = 0.30f),
                        0.55f to bg.copy(alpha = 0.65f),
                        1f to bg,
                    ),
                ),
            )
        }
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .statusBarsPadding()
                .padding(8.dp)
                .background(Color.Black.copy(alpha = 0.4f), CircleShape),
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.back),
                tint = Color.White,
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 168.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Box(
                Modifier
                    .size(width = 112.dp, height = 168.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Initials(title)
                AsyncImage(
                    model = poster,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        meta.joinToString("  ·  "),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                if (!genre.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        genre,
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

/** A titled block of text (cast, director…). With [collapsedLines] it opens fully when tapped. */
@Composable
internal fun InfoSection(title: String, text: String, collapsedLines: Int = Int.MAX_VALUE) {
    var expanded by remember { mutableStateOf(false) }
    val canExpand = collapsedLines != Int.MAX_VALUE
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (canExpand) Modifier.clickable { expanded = !expanded } else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(4.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.82f),
            maxLines = if (canExpand && !expanded) collapsedLines else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun formatMs(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
}

/** Credit line TMDB's terms ask for wherever its data is shown. */
@Composable
internal fun TmdbCredit() {
    Text(
        stringResource(R.string.tmdb_credit),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
    )
}

/** "Not this one?": search TMDB and pick the right movie / series, or turn online info off for this title. */
@Composable
internal fun TmdbPickDialog(
    initialQuery: String,
    tv: Boolean,
    vm: com.badboda.iptv.ui.MainViewModel,
    onPick: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf(com.badboda.iptv.data.TitleCleaner.clean(initialQuery).first) }
    var results by remember { mutableStateOf<List<com.badboda.iptv.data.TmdbApi.Candidate>?>(null) }
    var searchTick by remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(searchTick) {
        results = null
        results = vm.tmdbSearch(query, tv)
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tmdb_pick_title)) },
        text = {
            Column {
                TvTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { searchTick++ }) {
                            Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search))
                        }
                    },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { searchTick++ }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                val list = results
                if (list == null) {
                    Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.material3.CircularProgressIndicator()
                    }
                } else if (list.isEmpty()) {
                    Text(stringResource(R.string.empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(list.size) { i ->
                            val c = list[i]
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onPick(c.id) }
                                    .padding(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(width = 46.dp, height = 69.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                ) {
                                    AsyncImage(
                                        model = c.poster,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(c.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    if (c.year != null) {
                                        Text(c.year, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { onPick(null) }) {
                Text(stringResource(R.string.tmdb_none))
            }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** Cast with photos; tapping someone opens their page. */
@Composable
internal fun CastRow(people: List<com.badboda.iptv.data.Person>, onPerson: (com.badboda.iptv.data.Person) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            stringResource(R.string.cast),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.lazy.LazyRow(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(14.dp),
        ) {
            items(people.size) { i ->
                val p = people[i]
                Column(
                    Modifier
                        .width(84.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onPerson(p) }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                        contentAlignment = Alignment.Center,
                    ) {
                        Initials(p.name)
                        AsyncImage(
                            model = p.photo,
                            contentDescription = p.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        p.name,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    if (!p.role.isNullOrBlank()) {
                        Text(
                            p.role,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

/** "More like this — in your subscription": TMDB recommendations found in the library. */
@Composable
internal fun SimilarSection(
    details: com.badboda.iptv.data.Details,
    item: com.badboda.iptv.data.Item,
    vm: com.badboda.iptv.ui.MainViewModel,
    onOpen: (com.badboda.iptv.data.Item) -> Unit,
) {
    var similar by remember(details.tmdbId) { mutableStateOf<List<com.badboda.iptv.data.Item>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(details.tmdbId) {
        if (details.tmdbId != null) similar = runCatching { vm.similarInLibrary(details, item) }.getOrDefault(emptyList())
    }
    if (similar.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            stringResource(R.string.similar_in_library),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(10.dp))
        PosterRow(similar, onOpen)
    }
}

/**
 * Movie / series page frame.
 * Phone: the hero picture on top, then [content] in one scrolling list.
 * TV / tablet: full-screen backdrop, the poster on the side and the details scrolling next to it.
 */
@Composable
internal fun DetailPage(
    title: String,
    poster: String?,
    backdrop: String?,
    meta: List<String>,
    genre: String?,
    onBack: () -> Unit,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    val wide = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 720
    if (!wide) {
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.fillMaxSize().appBackground(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 40.dp),
        ) {
            item {
                if (com.badboda.iptv.ui.theme.LocalDusk.current) DuskDetailHero(title, poster, backdrop, meta, genre, onBack)
                else DetailHero(title, poster, backdrop, meta, genre, onBack)
            }
            content()
        }
        return
    }
    val bg = MaterialTheme.colorScheme.background
    Box(Modifier.fillMaxSize().appBackground()) {
        AsyncImage(
            model = backdrop ?: poster,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alpha = 0.55f,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to bg, 0.45f to bg.copy(alpha = 0.85f), 1f to bg.copy(alpha = 0.35f)),
            ),
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to bg)))
        Row(Modifier.fillMaxSize().statusBarsPadding().padding(start = 24.dp, end = 24.dp, top = 12.dp)) {
            Column(Modifier.width(230.dp)) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.background(Color.Black.copy(alpha = 0.4f), CircleShape),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back), tint = Color.White)
                }
                Spacer(Modifier.height(14.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f / 3f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    Initials(title)
                    AsyncImage(model = poster, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.width(28.dp))
            androidx.compose.foundation.lazy.LazyColumn(
                Modifier.weight(1f).widthIn(max = 860.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 52.dp, bottom = 40.dp),
            ) {
                item {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Text(title, style = MaterialTheme.typography.headlineLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (meta.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(meta.joinToString("  ·  "), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                        if (!genre.isNullOrBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(genre, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                content()
            }
        }
    }
}


/**
 * "Watch trailer": opens the YouTube app, or a browser. A TV without either says so instead of
 * doing nothing.
 */
@Composable
internal fun TrailerButton(trailer: String, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    OutlinedButton(
        onClick = {
            val url = if (trailer.startsWith("http")) trailer else "https://www.youtube.com/watch?v=$trailer"
            val opened = runCatching {
                context.startActivity(
                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.isSuccess
            if (!opened) {
                android.widget.Toast.makeText(context, com.badboda.iptv.R.string.trailer_no_app, android.widget.Toast.LENGTH_LONG).show()
            }
        },
        modifier = modifier.padding(horizontal = 16.dp),
    ) {
        androidx.compose.material3.Text(androidx.compose.ui.res.stringResource(com.badboda.iptv.R.string.trailer))
    }
}
