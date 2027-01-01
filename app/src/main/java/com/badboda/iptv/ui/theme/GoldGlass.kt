package com.badboda.iptv.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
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

/** Cream text on wine, gold text on the dark fill. */
val GoldInk = Color(0xFFFFF4DC)
val GoldText = Color(0xFFF6D783)

/** What is inside the gold frame: wine (main action), dark (other actions), gold (the chosen chip). */
enum class GoldFill { WINE, DARK, GOLD }

// A thick metal-looking gold frame, a thin dark line inside it, and a lightly shaded fill.
private val frame = Brush.verticalGradient(
    0f to Color(0xFFFBE7A8),
    0.3f to Color(0xFFD4A445),
    0.55f to Color(0xFF8E6218),
    0.75f to Color(0xFFC9973C),
    1f to Color(0xFFF2D58A),
)
private fun fillOf(kind: GoldFill) = when (kind) {
    GoldFill.WINE -> Brush.verticalGradient(0f to Color(0xFF8E1F2E), 0.55f to Color(0xFF6A1220), 1f to Color(0xFF4A0A15))
    GoldFill.DARK -> Brush.verticalGradient(0f to Color(0xFF3A2A22), 0.6f to Color(0xFF221610), 1f to Color(0xFF150C08))
    GoldFill.GOLD -> Brush.verticalGradient(0f to Color(0xFFF0C764), 0.55f to Color(0xFFD9A23E), 1f to Color(0xFFB27C22))
}

/** Draws the gold-framed button behind its content (any shape). No-op outside Dusk. */
@Composable
fun Modifier.goldFrame(kind: GoldFill, shape: Shape = CircleShape): Modifier {
    if (!LocalDusk.current) return this
    return this
        .shadow(4.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
        .clip(shape)
        .background(frame, shape)
        .padding(3.dp)
        .clip(shape)
        .background(fillOf(kind), shape)
        .drawWithContent {
            drawContent()
            // A soft light on the upper half only (kept low: the user wanted little shine).
            drawRect(
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.14f),
                    0.45f to Color.Transparent,
                    1f to Color.Transparent,
                ),
            )
        }
        .border(1.dp, Color(0x99281400), shape)
}

/** Old name: primary = wine, otherwise dark. */
@Composable
fun Modifier.goldGlass(primary: Boolean, shape: Shape = CircleShape): Modifier =
    goldFrame(if (primary) GoldFill.WINE else GoldFill.DARK, shape)

/** Round gold-framed button; [primary] = wine. */
@Composable
fun Modifier.goldGlassSafe(primary: Boolean): Modifier = goldGlass(primary, CircleShape)

/** A chip: gold inside when chosen, dark otherwise. */
@Composable
fun Modifier.goldChipSafe(selected: Boolean): Modifier = goldFrame(if (selected) GoldFill.GOLD else GoldFill.DARK, CircleShape)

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
        selectedLabelColor = Color(0xFF2A1500),
    )
