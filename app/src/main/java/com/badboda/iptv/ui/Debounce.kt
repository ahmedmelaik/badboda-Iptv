package com.badboda.iptv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay

/**
 * [value] once it has stopped changing for [millis] ms, so a search runs when the typing
 * pauses instead of on every letter. Clearing the text applies at once.
 */
@Composable
fun rememberDebounced(value: String, millis: Long = 250): String {
    val settled by produceState(value, value) {
        if (value.isNotBlank()) delay(millis)
        this.value = value
    }
    return settled
}
