package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.NoteEditorState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteEditorSheet(
    editorState: NoteEditorState,
    onUpdate: ((NoteEditorState) -> NoteEditorState) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        if (editorState.isEditing) R.string.edit_note_title else R.string.new_note_title
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cancel)
                    )
                }
            }

            val resolvedTitleErr = editorState.titleErrorRes?.let { stringResource(it) } ?: editorState.titleError
            OutlinedTextField(
                value = editorState.title,
                onValueChange = { value ->
                    onUpdate { it.copy(title = value, titleError = null, titleErrorRes = null) }
                },
                label = { Text(stringResource(R.string.note_title_label)) },
                placeholder = { Text(stringResource(R.string.note_title_placeholder)) },
                isError = resolvedTitleErr != null,
                supportingText = resolvedTitleErr?.let { err -> { Text(err) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_note_title")
            )

            val resolvedContentErr = editorState.contentErrorRes?.let { stringResource(it) } ?: editorState.contentError
            OutlinedTextField(
                value = editorState.content,
                onValueChange = { value ->
                    onUpdate { it.copy(content = value, contentError = null, contentErrorRes = null) }
                },
                label = { Text(stringResource(R.string.note_content_label)) },
                placeholder = { Text(stringResource(R.string.note_content_placeholder)) },
                isError = resolvedContentErr != null,
                supportingText = resolvedContentErr?.let { err -> { Text(err) } },
                minLines = 6,
                maxLines = 14,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_note_content")
            )

            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = editorState.isPinned,
                    onClick = { onUpdate { it.copy(isPinned = !it.isPinned) } },
                    label = {
                        Text(
                            stringResource(
                                if (editorState.isPinned) R.string.pinned_to_top else R.string.pin_to_top
                            )
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (editorState.isPinned) {
                                Icons.Rounded.PushPin
                            } else {
                                Icons.Outlined.PushPin
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = onSave,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("save_note_button")
            ) {
                Text(
                    text = stringResource(
                        if (editorState.isEditing) R.string.update_note else R.string.save_note
                    ),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
