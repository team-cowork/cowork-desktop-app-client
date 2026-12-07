package com.cowork.desktop.client.feature.main.ui

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue

@Composable
internal fun ChatInput(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailingIcon: (@Composable () -> Unit)? = null,
) {
    var edit by remember { mutableStateOf(TextFieldValue(value)) }
    val field = if (edit.text == value) edit else TextFieldValue(value, TextRange(value.length))

    fun update(next: TextFieldValue) {
        edit = next
        if (next.text != value) onValueChange(next.text)
    }

    OutlinedTextField(
        value = field,
        onValueChange = ::update,
        modifier = modifier.onPreviewKeyEvent { event ->
            if (!enabled || event.type != KeyEventType.KeyDown ||
                (event.key != Key.Enter && event.key != Key.NumPadEnter) ||
                event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
            ) return@onPreviewKeyEvent false

            if (event.isShiftPressed) {
                val selection = field.selection
                val text = value.replaceRange(selection.min, selection.max, "\n")
                update(TextFieldValue(text, TextRange(selection.min + 1)))
            } else if (value.isNotBlank()) {
                onSend()
            }
            true
        },
        placeholder = { Text(placeholder) },
        enabled = enabled,
        trailingIcon = trailingIcon,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { if (value.isNotBlank()) onSend() }),
    )
}
