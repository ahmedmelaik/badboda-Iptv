package com.badboda.iptv.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.badboda.iptv.R

/** "New version available" → download with progress → Android's installer. */
@Composable
fun UpdateDialog(vm: MainViewModel) {
    val u = vm.update
    val release = u.release ?: return
    val downloading = u.downloadId != null
    val p = u.progress
    // The remote starts on the main button, so it's clear what OK will do.
    val mainFocus = remember { FocusRequester() }
    LaunchedEffect(downloading, p == 1f, p == -1f) {
        kotlinx.coroutines.delay(150)
        runCatching { mainFocus.requestFocus() }
    }
    AlertDialog(
        onDismissRequest = { if (!downloading) vm.dismissUpdate() },
        title = { Text(stringResource(R.string.update_title_fmt, release.versionName)) },
        text = {
            Column {
                if (release.notes.isNotBlank()) {
                    Text(
                        release.notes,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()),
                    )
                }
                if (downloading) {
                    Spacer(Modifier.height(14.dp))
                    when {
                        p == -1f -> Text(stringResource(R.string.download_failed), color = MaterialTheme.colorScheme.error)
                        p == 1f && u.needsPermission -> Text(stringResource(R.string.update_allow_install))
                        p == 1f -> Text(stringResource(R.string.update_installing))
                        else -> {
                            Text(
                                if (p != null) stringResource(R.string.downloading_fmt, (p * 100).toInt())
                                else stringResource(R.string.downloading),
                            )
                            Spacer(Modifier.height(6.dp))
                            if (p != null) {
                                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                !downloading || p == -1f -> DialogButton(
                    stringResource(R.string.update_now), { vm.startUpdate() }, Modifier.focusRequester(mainFocus), primary = true,
                )
                p == 1f -> DialogButton(
                    stringResource(R.string.update_install), { vm.installDownloadedUpdate() }, Modifier.focusRequester(mainFocus), primary = true,
                )
                else -> Unit
            }
        },
        dismissButton = {
            if (!downloading) {
                Column {
                    DialogButton(stringResource(R.string.later), { vm.dismissUpdate() })
                    DialogButton(stringResource(R.string.update_skip), { vm.skipUpdate() })
                }
            } else {
                DialogButton(
                    stringResource(R.string.close),
                    { vm.dismissUpdate() },
                    if (p != 1f && p != -1f) Modifier.focusRequester(mainFocus) else Modifier,
                )
            }
        },
    )
}
