package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.softCard
import com.badboda.iptv.ui.theme.appBackground
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.badboda.iptv.R
import com.badboda.iptv.data.Source
import com.badboda.iptv.data.SourceType
import com.badboda.iptv.ui.FocusCard
import com.badboda.iptv.ui.UiState

@Composable
fun SourcesScreen(
    state: UiState,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Source) -> Unit,
    onSelect: (Source) -> Unit,
    onDelete: (Source) -> Unit,
    tmdbToken: String = "",
    onSaveTmdbToken: (String) -> Unit = {},
    updatesEnabled: Boolean = false,
    updateChecking: Boolean = false,
    updateMessage: String? = null,
    onCheckUpdates: () -> Unit = {},
) {
    var toDelete by remember { mutableStateOf<Source?>(null) }

    Column(Modifier.fillMaxSize().appBackground().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Text(
                stringResource(R.string.playlists),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Button(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.add_playlist))
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(state.sources) { source ->
                val active = source.id == state.active?.id
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FocusCard(
                        onClick = { onSelect(source) },
                        selected = active,
                        modifier = Modifier.weight(1f),
                        focusedScale = 1.02f,
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(source.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (source.type == SourceType.XTREAM) stringResource(R.string.type_xtream)
                                    else stringResource(R.string.type_m3u),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (active) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = stringResource(R.string.active),
                                    tint = MaterialTheme.colorScheme.secondary,
                                )
                            }
                        }
                    }
                    IconButton(onClick = { onEdit(source) }) {
                        Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.edit))
                    }
                    IconButton(onClick = { toDelete = source }) {
                        Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.delete))
                    }
                }
            }
            item {
                ThemeSettings()
            }
            item {
                TmdbSettings(tmdbToken, onSaveTmdbToken)
            }
            item {
                SubtitleSettings()
            }
            item {
                DownloadSettings()
            }
            item {
                UpdatesCard(updatesEnabled, updateChecking, updateMessage, onCheckUpdates)
            }
        }
    }

    toDelete?.let { source ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text(stringResource(R.string.delete_confirm, source.name)) },
            confirmButton = {
                TextButton(onClick = { onDelete(source); toDelete = null }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** Day / night look: like the phone, always light, or always dark. */
@Composable
private fun ThemeSettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val mode by com.badboda.iptv.data.AppPrefs.themeMode
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .softCard(androidx.compose.foundation.shape.RoundedCornerShape(18.dp), 18.dp)
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.theme_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                com.badboda.iptv.data.AppPrefs.THEME_SYSTEM to R.string.theme_system,
                com.badboda.iptv.data.AppPrefs.THEME_LIGHT to R.string.theme_light,
                com.badboda.iptv.data.AppPrefs.THEME_DARK to R.string.theme_dark,
            ).forEach { (value, label) ->
                androidx.compose.material3.FilterChip(
                    selected = mode == value,
                    onClick = { com.badboda.iptv.data.AppPrefs.setThemeMode(context, value) },
                    label = { Text(stringResource(label)) },
                )
            }
        }
    }
}

/** Where the user pastes the TMDB "API Read Access Token" used for online movie / episode info. */
@Composable
private fun TmdbSettings(current: String, onSave: (String) -> Unit) {
    var text by remember(current) { mutableStateOf(current) }
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .softCard(androidx.compose.foundation.shape.RoundedCornerShape(18.dp), 18.dp)
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.tmdb_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(if (current.isNotBlank()) R.string.tmdb_on else R.string.tmdb_off),
            style = MaterialTheme.typography.bodySmall,
            color = if (current.isNotBlank()) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        androidx.compose.material3.OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.tmdb_token)) },
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Button(onClick = {
            onSave(text)
            android.widget.Toast.makeText(context, R.string.saved, android.widget.Toast.LENGTH_SHORT).show()
        }) {
            Text(stringResource(R.string.save))
        }
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.tmdb_credit),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** OpenSubtitles API key (and an optional account for more downloads a day). */
@Composable
private fun SubtitleSettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var key by remember { mutableStateOf(com.badboda.iptv.data.Subtitles.apiKey(context)) }
    var user by remember { mutableStateOf(com.badboda.iptv.data.Subtitles.username(context)) }
    var pass by remember { mutableStateOf("") }
    var enabled by remember { mutableStateOf(com.badboda.iptv.data.Subtitles.enabled(context)) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .softCard(androidx.compose.foundation.shape.RoundedCornerShape(18.dp), 18.dp)
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.subs_settings_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(if (enabled) R.string.subs_settings_on else R.string.subs_settings_off),
            style = MaterialTheme.typography.bodySmall,
            color = if (enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        androidx.compose.material3.OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text(stringResource(R.string.subs_api_key)) },
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.OutlinedTextField(
            value = user,
            onValueChange = { user = it },
            label = { Text(stringResource(R.string.subs_username)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.OutlinedTextField(
            value = pass,
            onValueChange = { pass = it },
            label = {
                Text(
                    stringResource(
                        if (com.badboda.iptv.data.Subtitles.hasPassword(context)) R.string.subs_password_saved
                        else R.string.subs_password,
                    ),
                )
            },
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Button(onClick = {
            com.badboda.iptv.data.Subtitles.saveSettings(context, key, user, pass.takeIf { it.isNotEmpty() || user.isBlank() })
            pass = ""
            enabled = com.badboda.iptv.data.Subtitles.enabled(context)
            android.widget.Toast.makeText(context, R.string.saved, android.widget.Toast.LENGTH_SHORT).show()
        }) {
            Text(stringResource(R.string.save))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.subs_settings_help),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Downloads: only on Wi-Fi (or any unmetered network, e.g. a TV on Ethernet). */
@Composable
private fun DownloadSettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var wifiOnly by remember { mutableStateOf(com.badboda.iptv.data.Downloads.wifiOnly(context)) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .softCard(androidx.compose.foundation.shape.RoundedCornerShape(18.dp), 18.dp)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.downloads_wifi_only), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.downloads_wifi_only_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        androidx.compose.material3.Switch(
            checked = wifiOnly,
            onCheckedChange = {
                wifiOnly = it
                com.badboda.iptv.data.Downloads.setWifiOnly(context, it)
            },
        )
    }
}

/** App version + "Check for updates" (sideloaded build). */
@Composable
private fun UpdatesCard(enabled: Boolean, checking: Boolean, message: String?, onCheck: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .softCard(androidx.compose.foundation.shape.RoundedCornerShape(18.dp), 18.dp)
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.updates_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.version_fmt, com.badboda.iptv.BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (enabled) {
            Spacer(Modifier.height(10.dp))
            Button(onClick = onCheck, enabled = !checking) {
                Text(stringResource(if (checking) R.string.checking else R.string.update_check))
            }
            if (message != null) {
                Spacer(Modifier.height(6.dp))
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}
