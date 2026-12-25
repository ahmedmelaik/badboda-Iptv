package com.badboda.iptv.ui.screens

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.badboda.iptv.R
import com.badboda.iptv.ui.TvTextField
import com.badboda.iptv.data.Profile
import com.badboda.iptv.data.Profiles
import com.badboda.iptv.ui.theme.appBackground
import kotlinx.coroutines.launch

/** Avatar colours (two-tone gradients). */
private val avatarColors = listOf(
    Color(0xFF8B6CFF) to Color(0xFF5B3FE0),
    Color(0xFFFF7A9A) to Color(0xFFE0457A),
    Color(0xFFFFB547) to Color(0xFFF08A24),
    Color(0xFF4FD1C5) to Color(0xFF1E9E95),
    Color(0xFF5AA9FF) to Color(0xFF2F6FE0),
    Color(0xFF7BD86B) to Color(0xFF3FA84A),
    Color(0xFFE27BFF) to Color(0xFFA449D6),
    Color(0xFFFF8A65) to Color(0xFFD84F2E),
)

/** Round avatar with the profile's first letter (and a lock badge when it has a PIN). */
@Composable
fun ProfileAvatar(profile: Profile, size: Dp, showLock: Boolean = true) {
    val (a, b) = avatarColors[profile.color.mod(avatarColors.size)]
    Box(Modifier.size(size)) {
        Box(
            Modifier.fillMaxSize().clip(CircleShape).background(Brush.linearGradient(listOf(a, b))),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                profile.name.trim().take(1).uppercase().ifBlank { "?" },
                color = Color.White,
                fontSize = (size.value * 0.42f).sp,
                style = MaterialTheme.typography.headlineMedium,
            )
        }
        if (showLock && profile.locked) {
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.32f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(size * 0.18f),
                )
            }
        }
    }
}

/**
 * "Who's watching?": pick a profile (PIN when it has one), add one, or manage them.
 * Shown at start when there's more than one profile or the profile is locked, and from Home.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfilesScreen(canClose: Boolean, startManaging: Boolean = false, onClose: () -> Unit) {
    val context = LocalContext.current
    val profiles by Profiles.all.collectAsStateWithLifecycle()
    val active by Profiles.active.collectAsStateWithLifecycle()
    var managing by remember { mutableStateOf(startManaging) }
    var pinFor by remember { mutableStateOf<Pair<Profile, Boolean>?>(null) } // profile, then edit?
    var editing by remember { mutableStateOf<Profile?>(null) }
    var creating by remember { mutableStateOf(false) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    fun open(p: Profile) {
        if (managing) {
            if (p.locked) pinFor = p to true else editing = p
        } else {
            if (p.locked) pinFor = p to false else Profiles.select(p.id)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .appBackground()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(32.dp))
        Text(
            stringResource(if (managing) R.string.profiles_manage else R.string.who_watching),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(36.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            profiles.forEachIndexed { i, p ->
                ProfileTile(
                    name = p.name,
                    highlighted = canClose && p.id == active,
                    modifier = if (i == 0) Modifier.focusRequester(firstFocus) else Modifier,
                    onClick = { open(p) },
                ) {
                    Box {
                        ProfileAvatar(p, 104.dp)
                        if (managing) {
                            Box(
                                Modifier.size(104.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = stringResource(R.string.profile_edit), tint = Color.White)
                            }
                        }
                    }
                }
            }
            if (profiles.size < 8) {
                ProfileTile(name = stringResource(R.string.profile_add), onClick = { creating = true }) {
                    Box(
                        Modifier
                            .size(104.dp)
                            .clip(CircleShape)
                            .border(2.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(44.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(40.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = { managing = !managing }) {
                Text(stringResource(if (managing) R.string.profiles_done else R.string.profiles_manage))
            }
            if (canClose) {
                TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
            }
        }
    }

    pinFor?.let { (p, edit) ->
        PinPadDialog(
            title = stringResource(R.string.pin_enter_fmt, p.name),
            check = { Profiles.checkPin(p, it) },
            onDone = {
                pinFor = null
                if (edit) editing = p else Profiles.select(p.id)
            },
            onDismiss = { pinFor = null },
        )
    }
    editing?.let { p ->
        ProfileEditorDialog(
            profile = p,
            onDismiss = { editing = null },
            onDelete = {
                Profiles.delete(context, p.id)
                editing = null
            },
        )
    }
    if (creating) {
        ProfileEditorDialog(profile = null, onDismiss = { creating = false }, onDelete = {})
    }
}

@Composable
private fun ProfileTile(
    name: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: () -> Unit,
    avatar: @Composable () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.1f else 1f, label = "tile")
    Column(
        modifier
            .width(120.dp)
            .scale(scale)
            .clip(RoundedCornerShape(20.dp))
            .then(
                if (focused) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
                else Modifier,
            )
            .clickable(interactionSource = source, indication = null, onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            if (highlighted) Modifier.border(3.dp, MaterialTheme.colorScheme.secondary, CircleShape).padding(4.dp)
            else Modifier.padding(4.dp),
        ) { avatar() }
        Spacer(Modifier.height(8.dp))
        Text(
            name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** Add or edit a profile: name, colour, optional PIN, delete. */
@Composable
private fun ProfileEditorDialog(profile: Profile?, onDismiss: () -> Unit, onDelete: () -> Unit) {
    var name by remember { mutableStateOf(profile?.name.orEmpty()) }
    var color by remember { mutableStateOf(profile?.color ?: Profiles.all.value.size % Profiles.COLORS) }
    // For a new profile, the PIN is chosen before saving.
    var newPin by remember { mutableStateOf<String?>(null) }
    var settingPin by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val current = profile?.let { p -> Profiles.all.value.firstOrNull { it.id == p.id } } ?: profile
    val preview = Profile(profile?.id ?: "new", name.ifBlank { "?" }, color, pinHash = if (current?.locked == true || newPin != null) "x" else null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (profile == null) R.string.profile_new else R.string.profile_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { ProfileAvatar(preview, 72.dp) }
                Spacer(Modifier.height(12.dp))
                TvTextField(
                    value = name,
                    onValueChange = { name = it.take(20) },
                    singleLine = true,
                    label = { Text(stringResource(R.string.profile_name)) },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.profile_color), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    avatarColors.forEachIndexed { i, (a, b) ->
                        val source = remember { MutableInteractionSource() }
                        val focused by source.collectIsFocusedAsState()
                        Box(
                            Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(a, b)))
                                .then(
                                    if (i == color || focused) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier,
                                )
                                .clickable(interactionSource = source, indication = null) { color = i },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (i == color) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.profile_pin_title), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.profile_pin_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                val hasPin = if (profile == null) newPin != null else current?.locked == true
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { settingPin = true }) {
                        Text(stringResource(if (hasPin) R.string.profile_pin_change else R.string.profile_pin_add))
                    }
                    if (hasPin) {
                        TextButton(onClick = {
                            if (profile == null) newPin = null else Profiles.setPin(profile.id, null)
                        }) { Text(stringResource(R.string.profile_pin_remove)) }
                    }
                }
                if (profile != null && profile.id != Profiles.MAIN) {
                    Spacer(Modifier.height(16.dp))
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(R.string.profile_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    if (profile == null) Profiles.create(name, color, newPin) else Profiles.edit(profile.id, name, color)
                    onDismiss()
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )

    if (settingPin) {
        NewPinDialog(
            onDone = { pin ->
                settingPin = false
                if (profile == null) newPin = pin else Profiles.setPin(profile.id, pin)
            },
            onDismiss = { settingPin = false },
        )
    }
    if (confirmDelete && profile != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.profile_delete)) },
            text = { Text(stringResource(R.string.profile_delete_q, profile.name)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Choose a 4-digit PIN: type it, then again to confirm. */
@Composable
private fun NewPinDialog(onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var mismatch by remember { mutableStateOf(false) }
    val f = first
    if (f == null) {
        PinPadDialog(
            title = stringResource(R.string.pin_new),
            subtitle = if (mismatch) stringResource(R.string.pin_mismatch) else null,
            check = { true },
            onDone = { first = it; mismatch = false },
            onDismiss = onDismiss,
        )
    } else {
        PinPadDialog(
            title = stringResource(R.string.pin_confirm),
            check = { it == f },
            wrongText = stringResource(R.string.pin_mismatch),
            onDone = { onDone(it) },
            onDismiss = onDismiss,
            onWrong = { first = null; mismatch = true },
        )
    }
}

/** Four dots and a number pad (works by touch and with a TV remote). */
@Composable
fun PinPadDialog(
    title: String,
    subtitle: String? = null,
    check: (String) -> Boolean,
    onDone: (String) -> Unit,
    onDismiss: () -> Unit,
    wrongText: String? = null,
    onWrong: (() -> Unit)? = null,
) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val wrong = wrongText ?: stringResource(R.string.pin_wrong)
    val firstKey = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstKey.requestFocus() } }

    fun type(d: String) {
        if (pin.length >= 4) return
        pin += d
        error = null
        if (pin.length == 4) {
            val entered = pin
            if (check(entered)) {
                onDone(entered)
            } else {
                error = wrong
                pin = ""
                scope.launch {
                    for (x in listOf(18f, -16f, 12f, -8f, 4f, 0f)) shake.animateTo(x, tween(45))
                }
                onWrong?.invoke()
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            subtitle?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(18.dp))
            Row(
                Modifier.offset { IntOffset(shake.value.dp.roundToPx(), 0) },
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                repeat(4) { i ->
                    val filled = i < pin.length
                    Box(
                        Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (filled) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                error.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.height(18.dp),
            )
            Spacer(Modifier.height(8.dp))
            val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("", "0", "<"))
            // Number pads are always laid out the same way, also in Arabic.
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Ltr,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { k ->
                                when (k) {
                                    "" -> Spacer(Modifier.size(64.dp))
                                    "<" -> PadKey(onClick = { pin = pin.dropLast(1); error = null }) {
                                        Text("⌫", style = MaterialTheme.typography.headlineSmall)
                                    }
                                    else -> PadKey(
                                        modifier = if (k == "1") Modifier.focusRequester(firstKey) else Modifier,
                                        onClick = { type(k) },
                                    ) { Text(k, style = MaterialTheme.typography.headlineSmall) }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        }
    }
}

@Composable
private fun PadKey(modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    Box(
        modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(
                if (focused) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            )
            .clickable(interactionSource = source, indication = androidx.compose.material3.ripple(), onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}
