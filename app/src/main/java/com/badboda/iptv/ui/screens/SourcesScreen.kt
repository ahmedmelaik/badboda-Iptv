package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.tvFocusRing
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.badboda.iptv.ui.theme.softCard
import com.badboda.iptv.ui.theme.settingsCard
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
import androidx.compose.material3.OutlinedButton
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
import com.badboda.iptv.ui.TvTextField
import kotlinx.coroutines.launch
import com.badboda.iptv.ui.isTv
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.clickable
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
            Button(
                    modifier = Modifier.tvFocusRing(), onClick = onAdd) {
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
            item { ProfilesSettings() }
            item { HiddenCategoriesSettings() }
            if (com.badboda.iptv.data.CloudSync.enabled) {
                item { SyncSettings() }
            }
            item {
                ThemeSettings()
                LanguageSettings()
            }
            item {
                TmdbSettings(tmdbToken, onSaveTmdbToken)
            }
            item {
                SubtitleSettings()
            }
            item {
                DownloadSettings()
                PlaybackSettings()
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
                TextButton(
                    modifier = Modifier.tvFocusRing(), onClick = { onDelete(source); toDelete = null }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.tvFocusRing(), onClick = { toDelete = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** Who's watching: current profile, switch, manage. */
@Composable
private fun ProfilesSettings() {
    val profiles by com.badboda.iptv.data.Profiles.all.collectAsStateWithLifecycle()
    val active by com.badboda.iptv.data.Profiles.active.collectAsStateWithLifecycle()
    val p = profiles.firstOrNull { it.id == active } ?: return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .settingsCard()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(p, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.profiles), style = MaterialTheme.typography.titleMedium)
            Text(p.name, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(
                    modifier = Modifier.tvFocusRing(), onClick = { com.badboda.iptv.data.Profiles.openPicker() }) { Text(stringResource(R.string.profile_switch)) }
        TextButton(
                    modifier = Modifier.tvFocusRing(), onClick = { com.badboda.iptv.data.Profiles.openPicker(manage = true) }) { Text(stringResource(R.string.profiles_manage)) }
    }
}

/** How many categories this profile hides, with "Show all". */
@Composable
private fun HiddenCategoriesSettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val version = com.badboda.iptv.data.HiddenCategories.version.intValue
    val profile by com.badboda.iptv.data.Profiles.active.collectAsStateWithLifecycle()
    val count = remember(version, profile) { com.badboda.iptv.data.HiddenCategories.all(context).size }
    if (count == 0) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .settingsCard()
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.hidden_categories), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.hidden_categories_fmt, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(
                    modifier = Modifier.tvFocusRing(), onClick = { com.badboda.iptv.data.HiddenCategories.unhideAll(context) }) { Text(stringResource(R.string.show_all)) }
    }
}

/** Sign in so favorites, "continue watching" and subscriptions follow you to other devices. */
@Composable
internal fun SyncSettings(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val sync = com.badboda.iptv.data.CloudSync
    val st by sync.state
    var linkDialog by remember { mutableStateOf(false) }
    val tv = remember { context.isTv() }
    Column(
        modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .settingsCard()
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.sync_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            when {
                st.signedIn && st.linkedDevice -> stringResource(R.string.sync_linked_device)
                st.signedIn -> stringResource(R.string.sync_signed_in_fmt, st.who)
                else -> stringResource(R.string.sync_off)
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (st.signedIn) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        val code = st.pairingCode
        when {
            st.signedIn -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!st.linkedDevice) {
                    Button(
                    modifier = Modifier.tvFocusRing(), onClick = { linkDialog = true }) { Text(stringResource(R.string.sync_link_tv)) }
                }
                androidx.compose.material3.OutlinedButton(
                    modifier = Modifier.tvFocusRing(), onClick = { sync.signOut() }) {
                    Text(stringResource(R.string.sync_sign_out))
                }
            }
            code != null -> Column {
                Text(stringResource(R.string.sync_code_hint), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Text(
                    code.chunked(3).joinToString(" "),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.CircularProgressIndicator(Modifier.height(18.dp).width(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.sync_waiting), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.weight(1f))
                    TextButton(
                    modifier = Modifier.tvFocusRing(), onClick = { sync.stopPairing() }) { Text(stringResource(R.string.cancel)) }
                }
            }
            else -> {
                val google: @Composable () -> Unit = {
                    Button(
                    modifier = Modifier.tvFocusRing(),
                        onClick = {
                            val activity = context.findActivity() ?: return@Button
                            scope.launch { sync.signInWithGoogle(activity) }
                        },
                        enabled = !st.busy,
                    ) { Text(stringResource(R.string.sync_sign_in_google)) }
                }
                val pair: @Composable () -> Unit = {
                    androidx.compose.material3.OutlinedButton(
                    modifier = Modifier.tvFocusRing(), onClick = { sync.startPairing() }, enabled = !st.busy) {
                        Text(stringResource(R.string.sync_use_code))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // On a TV the code is the easy way; on a phone, Google.
                    if (tv) { pair(); google() } else { google(); pair() }
                }
            }
        }
        st.error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.sync_help),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (linkDialog) {
        var text by remember { mutableStateOf("") }
        var working by remember { mutableStateOf(false) }
        var failed by remember { mutableStateOf(false) }
        var sendSources by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { linkDialog = false },
            title = { Text(stringResource(R.string.sync_link_tv)) },
            text = {
                Column {
                    Text(stringResource(R.string.sync_link_hint), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    TvTextField(
                        value = text,
                        onValueChange = { text = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(6); failed = false },
                        singleLine = true,
                        label = { Text(stringResource(R.string.sync_code)) },
                        isError = failed,
                        supportingText = if (failed) ({ Text(stringResource(R.string.sync_code_wrong)) }) else null,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(checked = sendSources, onCheckedChange = { sendSources = it })
                        Text(stringResource(R.string.sync_send_sources), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    modifier = Modifier.tvFocusRing(),
                    enabled = text.length == 6 && !working,
                    onClick = {
                        working = true
                        scope.launch {
                            val ok = runCatching { sync.linkDevice(text, sendSources) }.getOrDefault(false)
                            working = false
                            if (ok) {
                                linkDialog = false
                                android.widget.Toast.makeText(context, R.string.sync_linked_ok, android.widget.Toast.LENGTH_LONG).show()
                            } else {
                                failed = true
                            }
                        }
                    },
                ) { Text(stringResource(R.string.sync_link)) }
            },
            dismissButton = { TextButton(
                    modifier = Modifier.tvFocusRing(), onClick = { linkDialog = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private fun android.content.Context.findActivity(): android.app.Activity? {
    var c: android.content.Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}

/** Day / night look: like the phone, always light, or always dark. */
/** The app's language: the device's, or one of the translations. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LanguageSettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) {
        var c: android.content.Context? = context
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        c as? android.app.Activity
    }
    val current = remember { com.badboda.iptv.data.AppLanguage.current(context) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .settingsCard()
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.language_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            (listOf("" to stringResource(R.string.language_system)) + com.badboda.iptv.data.AppLanguage.choices)
                .forEach { (code, label) ->
                    androidx.compose.material3.FilterChip(
                    modifier = Modifier.tvFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                        selected = current == code,
                        onClick = { activity?.let { com.badboda.iptv.data.AppLanguage.set(it, code) } },
                        label = { Text(label) },
                    )
                }
        }
    }
}

@Composable
private fun ThemeSettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val mode by com.badboda.iptv.data.AppPrefs.themeMode
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .settingsCard()
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.theme_title), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                com.badboda.iptv.data.AppPrefs.THEME_SYSTEM to R.string.theme_system,
                com.badboda.iptv.data.AppPrefs.THEME_LIGHT to R.string.theme_light,
                com.badboda.iptv.data.AppPrefs.THEME_DARK to R.string.theme_dark,
                com.badboda.iptv.data.AppPrefs.THEME_AMOLED to R.string.theme_amoled,
                com.badboda.iptv.data.AppPrefs.THEME_DUSK to R.string.theme_dusk,
            ).forEach { (value, label) ->
                androidx.compose.material3.FilterChip(
                    modifier = Modifier.tvFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                    selected = mode == value,
                    onClick = { com.badboda.iptv.data.AppPrefs.setThemeMode(context, value) },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        val effects by com.badboda.iptv.data.AppPrefs.effects
        Text(stringResource(R.string.effects_title), style = MaterialTheme.typography.titleSmall)
        Text(
            stringResource(R.string.effects_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                com.badboda.iptv.data.AppPrefs.EFFECTS_AUTO to R.string.effects_auto,
                com.badboda.iptv.data.AppPrefs.EFFECTS_FULL to R.string.effects_full,
                com.badboda.iptv.data.AppPrefs.EFFECTS_LIGHT to R.string.effects_light,
            ).forEach { (value, label) ->
                androidx.compose.material3.FilterChip(
                    modifier = Modifier.tvFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                    selected = effects == value,
                    onClick = { com.badboda.iptv.data.AppPrefs.setEffects(context, value) },
                    label = { Text(stringResource(label)) },
                )
            }
        }
        // TV home look: the section posters, a cinematic backdrop, or floating glass.
        // TV and tablets (the big-screen layout).
        val bigScreen = androidx.compose.ui.platform.LocalConfiguration.current.smallestScreenWidthDp >= 600
        if (remember { context.isTv() } || bigScreen) {
            Spacer(Modifier.height(14.dp))
            val home by com.badboda.iptv.data.AppPrefs.tvHome
            Text(stringResource(R.string.home_style_title), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    com.badboda.iptv.data.AppPrefs.HOME_CLASSIC to R.string.home_style_classic,
                    com.badboda.iptv.data.AppPrefs.HOME_CINEMATIC to R.string.home_style_cinematic,
                    com.badboda.iptv.data.AppPrefs.HOME_GLASS to R.string.home_style_glass,
                ).forEach { (value, label) ->
                    androidx.compose.material3.FilterChip(
                    modifier = Modifier.tvFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                        selected = home == value,
                        onClick = { com.badboda.iptv.data.AppPrefs.setTvHome(context, value) },
                        label = { Text(stringResource(label)) },
                    )
                }
            }
        }
    }
}

/** Where the user pastes the TMDB "API Read Access Token" used for online movie / episode info. */
@Composable
private fun TmdbSettings(current: String, onSave: (String) -> Unit) {
    var text by remember(current) { mutableStateOf(current) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val tmdb = remember { (context.applicationContext as com.badboda.iptv.BadbodaApp).repo.tmdb }
    var on by remember { mutableStateOf(tmdb.switchedOn) }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 16.dp)
            .settingsCard()
            .padding(16.dp),
    ) {
        // The whole title row switches TMDB on / off.
        Row(
            Modifier
                .fillMaxWidth()
                .tvFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                .clickable { on = !on; tmdb.switchedOn = on }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.tmdb_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(
                checked = on,
                onCheckedChange = null,
                modifier = Modifier.focusProperties { canFocus = false },
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(
                when {
                    !on -> R.string.tmdb_switched_off
                    current.isNotBlank() -> R.string.tmdb_on
                    else -> R.string.tmdb_off
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = if (on && current.isNotBlank()) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!on) return@Column
        Spacer(Modifier.height(10.dp))
        TvTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.tmdb_token)) },
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Button(
                    modifier = Modifier.tvFocusRing(), onClick = {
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
            .settingsCard()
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
        TvTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text(stringResource(R.string.subs_api_key)) },
            singleLine = true,
            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        TvTextField(
            value = user,
            onValueChange = { user = it },
            label = { Text(stringResource(R.string.subs_username)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        TvTextField(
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
        Button(
                    modifier = Modifier.tvFocusRing(), onClick = {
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
            .settingsCard()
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
    DownloadFolderSetting()
}

/** Where downloads are saved: Downloads/bodtv, or a folder the user picks (phone storage or a memory card). */
@Composable
private fun DownloadFolderSetting() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var label by remember { mutableStateOf(com.badboda.iptv.data.Downloads.folderLabel(context)) }
    var custom by remember { mutableStateOf(com.badboda.iptv.data.Downloads.customFolder(context) != null) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree(),
    ) { tree ->
        if (tree != null) {
            runCatching { com.badboda.iptv.data.Downloads.setCustomFolder(context, tree) }
                .onFailure {
                    android.widget.Toast.makeText(context, R.string.downloads_folder_failed, android.widget.Toast.LENGTH_LONG).show()
                }
            label = com.badboda.iptv.data.Downloads.folderLabel(context)
            custom = com.badboda.iptv.data.Downloads.customFolder(context) != null
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .settingsCard()
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.downloads_folder), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.downloads_folder_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                modifier = Modifier.tvFocusRing(),
                onClick = {
                    try {
                        picker.launch(null)
                    } catch (e: android.content.ActivityNotFoundException) {
                        android.widget.Toast.makeText(context, R.string.downloads_folder_none, android.widget.Toast.LENGTH_LONG).show()
                    }
                },
            ) { Text(stringResource(R.string.downloads_folder_change)) }
            if (custom) {
                TextButton(
                    modifier = Modifier.tvFocusRing(),
                    onClick = {
                        com.badboda.iptv.data.Downloads.setCustomFolder(context, null)
                        label = com.badboda.iptv.data.Downloads.folderLabel(context)
                        custom = false
                    },
                ) { Text(stringResource(R.string.downloads_folder_default)) }
            }
        }
    }
}

/** Player options: open Live on the last channel; on TVs, match the screen to the video's frame rate. */
@Composable
private fun PlaybackSettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val tv = remember { context.isTv() }
    var lastChannel by remember { mutableStateOf(com.badboda.iptv.data.AppPrefs.openLastChannel(context)) }
    SwitchCard(
        title = stringResource(R.string.open_last_channel_title),
        hint = stringResource(R.string.open_last_channel_hint),
        checked = lastChannel,
    ) {
        lastChannel = it
        com.badboda.iptv.data.AppPrefs.setOpenLastChannel(context, it)
    }
    if (tv) {
        var fps by remember { mutableStateOf(com.badboda.iptv.data.AppPrefs.matchFrameRate(context, true)) }
        SwitchCard(
            title = stringResource(R.string.match_fps_title),
            hint = stringResource(R.string.match_fps_hint),
            checked = fps,
        ) {
            fps = it
            com.badboda.iptv.data.AppPrefs.setMatchFrameRate(context, it)
        }
    }
}

/** A settings card with a title, a hint and an on / off switch. The whole card toggles it. */
@Composable
private fun SwitchCard(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .settingsCard()
            .clickable { onChange(!checked) }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.focusProperties { canFocus = false },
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
            .settingsCard()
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
            Button(
                    modifier = Modifier.tvFocusRing(), onClick = onCheck, enabled = !checking) {
                Text(stringResource(if (checking) R.string.checking else R.string.update_check))
            }
            if (message != null) {
                Spacer(Modifier.height(6.dp))
                Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}
