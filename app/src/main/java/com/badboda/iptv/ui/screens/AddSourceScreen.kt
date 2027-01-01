package com.badboda.iptv.ui.screens

import com.badboda.iptv.ui.theme.buttonFocusRing
import com.badboda.iptv.ui.theme.tvFocusRing
import com.badboda.iptv.ui.theme.appBackground
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import com.badboda.iptv.ui.theme.Button
import androidx.compose.material3.CircularProgressIndicator
import com.badboda.iptv.ui.theme.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import com.badboda.iptv.ui.theme.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.badboda.iptv.R
import com.badboda.iptv.ui.TvTextField
import com.badboda.iptv.data.LoginFailedException
import com.badboda.iptv.data.Source
import com.badboda.iptv.data.SourceType
import java.util.UUID

@Composable
fun AddSourceScreen(
    existing: Source?,
    onBack: () -> Unit,
    onSave: (Source, (Throwable?) -> Unit) -> Unit,
) {
    val context = LocalContext.current
    var type by rememberSaveable { mutableStateOf(existing?.type ?: SourceType.XTREAM) }
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var url by rememberSaveable { mutableStateOf(existing?.url.orEmpty()) }
    var username by rememberSaveable { mutableStateOf(existing?.username.orEmpty()) }
    var password by rememberSaveable { mutableStateOf(existing?.password.orEmpty()) }
    var userAgent by rememberSaveable { mutableStateOf(existing?.userAgent.orEmpty()) }
    var liveFormat by rememberSaveable { mutableStateOf(existing?.liveFormat ?: "ts") }
    var epgUrl by rememberSaveable { mutableStateOf(existing?.epgUrl.orEmpty()) }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var busy by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    val loginFailed = stringResource(R.string.login_failed)
    val localName = stringResource(R.string.local_playlist)

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            url = uri.toString()
            if (name.isBlank()) name = localName
        }
    }

    val valid = url.isNotBlank() && (type == SourceType.M3U || (username.isNotBlank() && password.isNotBlank()))

    Column(
        Modifier
            .fillMaxSize()
            .appBackground()
            .statusBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
            Text(
                stringResource(if (existing == null) R.string.add_playlist else R.string.edit_playlist),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }

        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    modifier = Modifier.buttonFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                    selected = type == SourceType.XTREAM,
                    onClick = { type = SourceType.XTREAM },
                    label = { Text(stringResource(R.string.type_xtream)) },
                )
                FilterChip(
                    modifier = Modifier.buttonFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)),
                    selected = type == SourceType.M3U,
                    onClick = { type = SourceType.M3U },
                    label = { Text(stringResource(R.string.type_m3u)) },
                )
            }

            TvTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.field_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )

            if (type == SourceType.XTREAM) {
                TvTextField(
                    value = url,
                    onValueChange = { url = it.trim() },
                    label = { Text(stringResource(R.string.field_server)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                TvTextField(
                    value = username,
                    onValueChange = { username = it.trim() },
                    label = { Text(stringResource(R.string.field_username)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                TvTextField(
                    value = password,
                    onValueChange = { password = it.trim() },
                    label = { Text(stringResource(R.string.field_password)) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                TvTextField(
                    value = url,
                    onValueChange = { url = it.trim() },
                    label = { Text(stringResource(R.string.field_m3u_url)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                    Text(stringResource(R.string.pick_file))
                }
            }

            OutlinedButton(onClick = { showAdvanced = !showAdvanced }) {
                Text(stringResource(R.string.advanced))
            }
            if (showAdvanced) {
                if (type == SourceType.XTREAM) {
                    Text(stringResource(R.string.live_format), style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                    modifier = Modifier.buttonFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)), selected = liveFormat == "ts", onClick = { liveFormat = "ts" }, label = { Text("TS") })
                        FilterChip(
                    modifier = Modifier.buttonFocusRing(androidx.compose.foundation.shape.RoundedCornerShape(8.dp)), selected = liveFormat == "m3u8", onClick = { liveFormat = "m3u8" }, label = { Text("HLS (m3u8)") })
                    }
                }
                if (type == SourceType.M3U) {
                    // Programme guide: the playlist usually names one itself; this overrides it.
                    TvTextField(
                        value = epgUrl,
                        onValueChange = { epgUrl = it },
                        label = { Text(stringResource(R.string.field_epg_url)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                TvTextField(
                    value = userAgent,
                    onValueChange = { userAgent = it },
                    label = { Text(stringResource(R.string.field_user_agent)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }

            Button(
                enabled = valid && !busy,
                onClick = {
                    busy = true
                    error = null
                    val source = Source(
                        id = existing?.id ?: UUID.randomUUID().toString(),
                        name = name.ifBlank { if (type == SourceType.XTREAM) username else localName },
                        type = type,
                        url = url,
                        username = if (type == SourceType.XTREAM) username else "",
                        password = if (type == SourceType.XTREAM) password else "",
                        userAgent = userAgent.trim(),
                        liveFormat = liveFormat,
                        epgUrl = if (type == SourceType.M3U) epgUrl.trim() else "",
                    )
                    onSave(source) { e ->
                        busy = false
                        if (e == null) onBack()
                        else error = com.badboda.iptv.ui.describeError(context, e)
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(10.dp))
                    Text(stringResource(R.string.checking))
                } else {
                    Text(stringResource(R.string.save))
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}
