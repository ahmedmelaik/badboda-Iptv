package com.badboda.iptv.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Dialog button that makes the remote's focus obvious: the focused one is filled with the accent
 * colour, has a white ring and grows a little; the others are plain outlines.
 */
@Composable
fun DialogButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "dlgBtn")
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .padding(4.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .heightIn(min = 44.dp)
            .widthIn(min = 96.dp)
            .clip(shape)
            .background(if (focused) accent else Color.Transparent)
            .border(
                width = if (focused) 3.dp else 1.5.dp,
                color = if (focused) Color.White else if (primary) accent else MaterialTheme.colorScheme.outline,
                shape = shape,
            )
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (focused) MaterialTheme.colorScheme.onPrimary else if (primary) accent else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (focused || primary) FontWeight.Bold else FontWeight.Medium,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}
