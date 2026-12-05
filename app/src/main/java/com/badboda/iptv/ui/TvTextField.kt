package com.badboda.iptv.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.badboda.iptv.R

/**
 * A text field that behaves on a TV remote: moving the focus onto it doesn't open the keyboard
 * (and doesn't trap left / right); pressing OK opens a small dialog to type in. On phones and
 * tablets it's a normal [OutlinedTextField].
 *
 * [live] sends every change right away (for search boxes); otherwise the text is applied on OK.
 */
@Composable
fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true,
    shape: Shape? = null,
    colors: TextFieldColors? = null,
    live: Boolean = false,
) {
    val context = LocalContext.current
    val tv = remember { context.isTv() }
    if (!tv) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            label = label,
            placeholder = placeholder,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            supportingText = supportingText,
            isError = isError,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            singleLine = singleLine,
            shape = shape ?: OutlinedTextFieldDefaults.shape,
            colors = colors ?: OutlinedTextFieldDefaults.colors(),
        )
        return
    }

    var editing by remember { mutableStateOf(false) }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val cs = MaterialTheme.colorScheme
    val fieldShape = shape ?: OutlinedTextFieldDefaults.shape
    Box(modifier) {
        // Looks like the normal field, but can't be focused or typed into itself.
        OutlinedTextField(
            value = value,
            onValueChange = {},
            enabled = false,
            readOnly = true,
            label = label,
            placeholder = placeholder,
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            supportingText = supportingText,
            isError = isError,
            visualTransformation = visualTransformation,
            singleLine = singleLine,
            shape = fieldShape,
            colors = OutlinedTextFieldDefaults.colors(
                disabledTextColor = cs.onSurface,
                disabledLabelColor = if (focused) cs.primary else cs.onSurfaceVariant,
                disabledPlaceholderColor = cs.onSurfaceVariant,
                disabledBorderColor = if (isError) cs.error else if (focused) cs.primary else cs.outline,
                disabledLeadingIconColor = cs.onSurfaceVariant,
                disabledTrailingIconColor = cs.onSurfaceVariant,
                disabledSupportingTextColor = if (isError) cs.error else cs.onSurfaceVariant,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            Modifier
                .matchParentSize()
                .then(if (focused) Modifier.border(2.dp, cs.primary, RoundedCornerShape(6.dp)) else Modifier)
                .clickable(interactionSource = source, indication = null) { editing = true },
        )
    }

    if (editing) {
        TextInputDialog(
            initial = value,
            label = label,
            visualTransformation = visualTransformation,
            keyboardOptions = keyboardOptions,
            singleLine = singleLine,
            onChange = if (live) onValueChange else null,
            onDone = { text ->
                editing = false
                onValueChange(text)
            },
            onDismiss = { editing = false },
        )
    }
}

@Composable
internal fun TextInputDialog(
    initial: String,
    label: @Composable (() -> Unit)?,
    visualTransformation: VisualTransformation,
    keyboardOptions: KeyboardOptions,
    singleLine: Boolean,
    onChange: ((String) -> Unit)?,
    onDone: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    onChange?.invoke(it.text)
                },
                label = label,
                singleLine = singleLine,
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions.copy(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDone(text.text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onDone(text.text) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
