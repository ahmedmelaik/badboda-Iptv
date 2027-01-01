package com.badboda.iptv.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.FilledTonalIconButton as M3TonalIconButton
import androidx.compose.material3.FilterChip as M3FilterChip
import androidx.compose.material3.OutlinedButton as M3OutlinedButton

/*
 * The app's buttons. In the Dusk theme they are hollow: a gold outline with gold text, filled with
 * gold only while pressed or under the remote's focus. Play buttons ([Button] with play = true) are
 * the one exception: wine inside the gold outline. In every other theme these are the plain
 * Material buttons. Screens import these instead of the Material ones.
 */

/** Cream text on wine, gold text and lines, dark text on gold. */
val GoldInk = Color(0xFFFFF4DC)
val GoldText = Color(0xFFF0D196)
private val GoldLine = Color(0xFFD9B36A)
private val GoldLineDim = Color(0xFF8F7045)
private val GoldTextDim = Color(0xFFD8C39C)
private val OnGold = Color(0xFF2A0F19)
private val Wine = Color(0xFF7A1A2B)

private class GoldLook(val fill: Color, val content: Color, val border: BorderStroke)

@Composable
private fun goldLook(
    source: MutableInteractionSource,
    strong: Boolean,
    enabled: Boolean = true,
    play: Boolean = false,
    overPicture: Boolean = false,
): GoldLook {
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val active = enabled && (pressed || focused)
    val line = if (strong) GoldLine else GoldLineDim
    return GoldLook(
        fill = when {
            active -> GoldLine
            play && enabled -> Wine
            overPicture -> Color.Black.copy(alpha = 0.35f)
            else -> Color.Transparent
        },
        content = when {
            active -> OnGold
            play -> GoldInk
            strong -> GoldText
            else -> GoldTextDim
        },
        border = when {
            enabled && focused -> BorderStroke(3.dp, Color.White) // the remote's focus must be very clear
            else -> BorderStroke(if (strong) 1.5.dp else 1.dp, if (enabled) line else line.copy(alpha = 0.35f))
        },
    )
}

/** Main action. [play] marks the play / watch buttons, which stay wine in Dusk. */
@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    play: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    if (!LocalDusk.current) {
        M3Button(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
        return
    }
    val source = remember { MutableInteractionSource() }
    val look = goldLook(source, strong = true, enabled = enabled, play = play)
    M3OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = look.fill,
            contentColor = look.content,
            disabledContentColor = look.content.copy(alpha = 0.4f),
        ),
        border = look.border,
        interactionSource = source,
        content = content,
    )
}

/** Second action: a thinner, quieter outline in Dusk. */
@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    if (!LocalDusk.current) {
        M3OutlinedButton(onClick = onClick, modifier = modifier, enabled = enabled, content = content)
        return
    }
    val source = remember { MutableInteractionSource() }
    val look = goldLook(source, strong = false, enabled = enabled)
    M3OutlinedButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = look.fill,
            contentColor = look.content,
            disabledContentColor = look.content.copy(alpha = 0.4f),
        ),
        border = look.border,
        interactionSource = source,
        content = content,
    )
}

/** Round icon button. [overPicture] puts a light shade inside so the outline shows on bright posters. */
@Composable
fun FilledTonalIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    overPicture: Boolean = false,
    content: @Composable () -> Unit,
) {
    if (!LocalDusk.current) {
        M3TonalIconButton(onClick = onClick, modifier = modifier, content = content)
        return
    }
    val source = remember { MutableInteractionSource() }
    val look = goldLook(source, strong = true, overPicture = overPicture)
    androidx.compose.material3.OutlinedIconButton(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        colors = IconButtonDefaults.outlinedIconButtonColors(containerColor = look.fill, contentColor = look.content),
        border = look.border,
        interactionSource = source,
        content = content,
    )
}

/** Choice chip. In Dusk the chosen one has a thicker, brighter outline. */
@Composable
fun FilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!LocalDusk.current) {
        M3FilterChip(selected = selected, onClick = onClick, label = label, modifier = modifier)
        return
    }
    val source = remember { MutableInteractionSource() }
    val look = goldLook(source, strong = false)
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val text = if (selected && !pressed && !focused) Color(0xFFFFE9BF) else look.content
    M3FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier,
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = look.fill,
            labelColor = text,
            selectedContainerColor = look.fill,
            selectedLabelColor = text,
        ),
        border = if (selected && !focused) BorderStroke(2.5.dp, GoldText) else look.border,
        interactionSource = source,
    )
}

/** Icon colour inside a button: follows the button in Dusk (dark on gold), [normal] elsewhere. */
@Composable
fun buttonIconTint(normal: Color): Color = if (LocalDusk.current) LocalContentColor.current else normal

/** Remote focus ring for these buttons and chips. Dusk buttons draw their own ring, so none is added there. */
@Composable
fun Modifier.buttonFocusRing(shape: androidx.compose.ui.graphics.Shape = CircleShape): Modifier =
    if (LocalDusk.current) this else tvFocusRing(shape)
