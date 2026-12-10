package com.cowork.desktop.client.feature.main.ui

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import com.cowork.desktop.client.ui.component.keycap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.unit.dp
import com.cowork.desktop.client.ui.icon.PixelIcons

internal class ChatDraft {
    var text by mutableStateOf("")
        private set
    var revision = 0L
        private set

    fun edit(value: String) {
        text = value
        revision++
    }

    fun clearIfUnchanged(submittedRevision: Long) {
        if (revision == submittedRevision) edit("")
    }
}

@Composable
internal fun ChatInput(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    sendEnabled: Boolean = true,
) {
    var edit by remember { mutableStateOf(TextFieldValue(value)) }
    val field = if (edit.text == value) edit else TextFieldValue(value, TextRange(value.length))
    val canSend = enabled && sendEnabled && value.isNotBlank()

    fun update(next: TextFieldValue) {
        edit = next
        if (next.text != value) onValueChange(next.text)
    }

    OutlinedTextField(
        value = field,
        onValueChange = ::update,
        modifier = modifier.heightIn(min = 64.dp).onPreviewKeyEvent { event ->
            if (!enabled || event.type != KeyEventType.KeyDown ||
                (event.key != Key.Enter && event.key != Key.NumPadEnter) ||
                event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
            ) return@onPreviewKeyEvent false

            if (event.isShiftPressed) {
                val selection = field.selection
                val text = value.replaceRange(selection.min, selection.max, "\n")
                update(TextFieldValue(text, TextRange(selection.min + 1)))
            } else if (canSend) {
                onSend()
            }
            true
        },
        placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyMedium) },
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        textStyle = MaterialTheme.typography.bodyMedium,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        ),
        maxLines = 5,
        trailingIcon = {
            // 디자인 시스템 IconButton S(36, 아이콘 16) 채움 + 키캡 띠
            val shape = MaterialTheme.shapes.small
            val source = remember { MutableInteractionSource() }
            FilledIconButton(
                onClick = onSend, enabled = canSend, shape = shape,
                modifier = Modifier.padding(end = 8.dp).size(36.dp).keycap(shape, canSend, source),
                colors = IconButtonDefaults.filledIconButtonColors(
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                ),
                interactionSource = source,
            ) {
                Icon(PixelIcons.Send, "전송", Modifier.size(16.dp))
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
    )
}
