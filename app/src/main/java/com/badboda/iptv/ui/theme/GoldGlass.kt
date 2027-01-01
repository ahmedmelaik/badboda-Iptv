package com.badboda.iptv.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/*
 * The Dusk theme's buttons: thick rounded glass with a shiny gold rim, a light line along the top
 * edge and a soft shadow under it. Primary buttons have gold inside the glass, the others dark glass
 * with gold text. Outside Dusk every helper here leaves the normal Material look alone.
 */

/** Cream text on the gold glass, gold text on the dark glass. */
val GoldInk = Color(0xFFFFF4DC)
val GoldText = Color(0xFFF6D783)

// Kept fairly flat (the user's choice): a soft gold rim, little shine.
private val rim = Brush.verticalGradient(
    0f to Color(0xFFF3D99A),
    0.5f to Color(0xFFC99A45),
    1f to Color(0xFFE2BE6E),
)
private val goldFill = Brush.verticalGradient(
    0f to Color(0xC8D9A951),
    1f to Color(0xC8A8762E),
)
private val darkFill = Brush.verticalGradient(
    0f to Color(0xCC4A1C2C),
    1f to Color(0xE62A0F1A),
)

/** Draws the gold glass behind a button (any shape). No-op outside Dusk. */
@Composable
fun Modifier.goldGlass(primary: Boolean, shape: Shape = CircleShape): Modifier {
    if (!LocalDusk.current) return this
    return this
        .shadow(3.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
        .clip(shape)
        .background(if (primary) goldFill else darkFill, shape)
        .drawWithContent {
            drawContent()
            // Light along the top edge of the glass and a darker band at the bottom.
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.12f),
                    0.25f to Color.Transparent,
                    1f to Color.Transparent,
                ),
            )
            drawLine(
                Color.White.copy(alpha = 0.22f),
                Offset(size.height * 0.45f, 2.dp.toPx()),
                Offset(size.width - size.height * 0.45f, 2.dp.toPx()),
                strokeWidth = 1.dp.toPx(),
            )
        }
        .border(1.2.dp, rim, shape)
}

/** Same as [goldGlass] with the round button shape. */
@Composable
fun Modifier.goldGlassSafe(primary: Boolean): Modifier = goldGlass(primary, CircleShape)

@Composable
fun goldButtonColors(primary: Boolean = true): ButtonColors =
    if (!LocalDusk.current) {
        if (primary) ButtonDefaults.buttonColors() else ButtonDefaults.outlinedButtonColors()
    } else {
        ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = if (primary) GoldInk else GoldText,
        )
    }

/** Outlined buttons lose their outline in Dusk (the gold rim replaces it). */
@Composable
fun goldOutline(default: BorderStroke?): BorderStroke? = if (LocalDusk.current) null else default

@Composable
fun goldIconButtonColors(): IconButtonColors =
    if (!LocalDusk.current) IconButtonDefaults.filledTonalIconButtonColors()
    else IconButtonDefaults.filledTonalIconButtonColors(containerColor = Color.Transparent, contentColor = GoldText)

@Composable
fun goldChipColors(): SelectableChipColors =
    if (!LocalDusk.current) FilterChipDefaults.filterChipColors()
    else FilterChipDefaults.filterChipColors(
        containerColor = Color.Transparent,
        labelColor = GoldText.copy(alpha = 0.75f),
        selectedContainerColor = Color.Transparent,
        selectedLabelColor = GoldInk,
    )
