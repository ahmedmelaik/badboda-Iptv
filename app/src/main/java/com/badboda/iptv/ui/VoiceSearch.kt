package com.badboda.iptv.ui

import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.badboda.iptv.R
import com.badboda.iptv.ui.screens.AppIcons

/** Search by voice: Android's speech recognizer (Google on phones and TVs). */
object VoiceSearch {
    /** Bumped by the remote's search key; Home starts listening when it changes. */
    val requests = mutableIntStateOf(0)
}

/** Returns a function that listens and hands the recognised text to [onResult]. */
@Composable
fun rememberVoiceSearch(onResult: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val prompt = stringResource(R.string.voice_prompt)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val text = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!text.isNullOrBlank()) onResult(text.trim())
    }
    return {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PROMPT, prompt)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        try {
            launcher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(context, R.string.voice_unavailable, Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
fun VoiceButton(onResult: (String) -> Unit, modifier: Modifier = Modifier) {
    val listen = rememberVoiceSearch(onResult)
    IconButton(onClick = listen, modifier = modifier) {
        Icon(AppIcons.Mic, contentDescription = stringResource(R.string.voice_search))
    }
}
