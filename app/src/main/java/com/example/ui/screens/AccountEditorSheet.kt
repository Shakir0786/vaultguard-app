package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.VaultCategory
import com.example.security.PasswordGenerator
import com.example.security.PasswordStrength
import com.example.ui.AccountEditorState
import com.example.ui.theme.VaultError
import com.example.ui.theme.VaultMonoFontFamily
import com.example.ui.theme.VaultSuccess
import com.example.ui.theme.VaultWarning
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountEditorSheet(
    editorState: AccountEditorState,
    onUpdate: ((AccountEditorState) -> AccountEditorState) -> Unit,
    onGeneratePassword: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPassword by remember { mutableStateOf(false) }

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
                        if (editorState.isEditing) {
                            R.string.edit_account_title
                        } else {
                            R.string.add_account_title
                        }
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
            // Service / App Name
            OutlinedTextField(
                value = editorState.title,
                onValueChange = { value ->
                    onUpdate { it.copy(title = value, titleError = null, titleErrorRes = null) }
                },
                label = { Text(stringResource(R.string.field_service_label)) },
                isError = resolvedTitleErr != null,
                supportingText = resolvedTitleErr?.let { err -> { Text(err) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_title")
            )

            val resolvedUserErr = editorState.usernameErrorRes?.let { stringResource(it) } ?: editorState.usernameError
            // Username / Handle
            OutlinedTextField(
                value = editorState.username,
                onValueChange = { value ->
                    onUpdate { it.copy(username = value, usernameError = null, usernameErrorRes = null) }
                },
                label = { Text(stringResource(R.string.field_username_label)) },
                isError = resolvedUserErr != null,
                supportingText = resolvedUserErr?.let { err -> { Text(err) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_username")
            )

            // Email (Optional)
            OutlinedTextField(
                value = editorState.email,
                onValueChange = { value ->
                    onUpdate { it.copy(email = value) }
                },
                label = { Text(stringResource(R.string.field_email_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_email")
            )

            // Phone Number (Optional)
            OutlinedTextField(
                value = editorState.phone,
                onValueChange = { value ->
                    onUpdate { it.copy(phone = value) }
                },
                label = { Text(stringResource(R.string.field_phone_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Phone,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_phone")
            )

            val resolvedPassErr = editorState.passwordErrorRes?.let { stringResource(it) } ?: editorState.passwordError
            // Password + Visibility + Generator Toggle
            OutlinedTextField(
                value = editorState.password,
                onValueChange = { value ->
                    onUpdate { it.copy(password = value, passwordError = null, passwordErrorRes = null) }
                },
                label = { Text(stringResource(R.string.field_password_label)) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    fontFamily = VaultMonoFontFamily
                ),
                isError = resolvedPassErr != null,
                supportingText = resolvedPassErr?.let { err -> { Text(err) } },
                singleLine = true,
                visualTransformation = if (showPassword) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                ),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) {
                                    Icons.Rounded.VisibilityOff
                                } else {
                                    Icons.Rounded.Visibility
                                },
                                contentDescription = stringResource(R.string.toggle_password_cd)
                            )
                        }
                        IconButton(
                            onClick = {
                                onGeneratePassword()
                                showPassword = true
                            },
                            modifier = Modifier.testTag("quick_generate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = stringResource(R.string.generate_password),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_password")
            )

            // Live Strength Meter
            if (editorState.password.isNotEmpty()) {
                val strength = PasswordGenerator.evaluateStrength(editorState.password)
                val barColor = when (strength) {
                    PasswordStrength.WEAK -> VaultError
                    PasswordStrength.FAIR -> VaultWarning
                    PasswordStrength.STRONG -> MaterialTheme.colorScheme.primary
                    PasswordStrength.EXCELLENT -> VaultSuccess
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.password_strength_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        PasswordStrengthBadge(strength = strength)
                    }
                    LinearProgressIndicator(
                        progress = { strength.score },
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                }
            }

            // Expandable Strong Password Generator
            OutlinedButton(
                onClick = {
                    onUpdate { it.copy(showGenerator = !it.showGenerator) }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (editorState.showGenerator) {
                            R.string.hide_password_generator
                        } else {
                            R.string.show_password_generator
                        }
                    )
                )
            }

            AnimatedVisibility(visible = editorState.showGenerator) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.generator_length, editorState.genOptions.length),
                                style = MaterialTheme.typography.labelLarge
                            )
                            Button(
                                onClick = {
                                    onGeneratePassword()
                                    showPassword = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("generator_apply_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.regenerate_cd),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.generator_action))
                            }
                        }

                        Slider(
                            value = editorState.genOptions.length.toFloat(),
                            onValueChange = { raw ->
                                onUpdate {
                                    it.copy(
                                        genOptions = it.genOptions.copy(length = raw.roundToInt())
                                    )
                                }
                            },
                            valueRange = 8f..32f,
                            steps = 23
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val opts = editorState.genOptions
                            FilterChip(
                                selected = opts.includeUppercase,
                                onClick = {
                                    onUpdate {
                                        it.copy(genOptions = opts.copy(includeUppercase = !opts.includeUppercase))
                                    }
                                },
                                label = { Text("A-Z") }
                            )
                            FilterChip(
                                selected = opts.includeLowercase,
                                onClick = {
                                    onUpdate {
                                        it.copy(genOptions = opts.copy(includeLowercase = !opts.includeLowercase))
                                    }
                                },
                                label = { Text("a-z") }
                            )
                            FilterChip(
                                selected = opts.includeDigits,
                                onClick = {
                                    onUpdate {
                                        it.copy(genOptions = opts.copy(includeDigits = !opts.includeDigits))
                                    }
                                },
                                label = { Text("0-9") }
                            )
                            FilterChip(
                                selected = opts.includeSymbols,
                                onClick = {
                                    onUpdate {
                                        it.copy(genOptions = opts.copy(includeSymbols = !opts.includeSymbols))
                                    }
                                },
                                label = { Text("!@#\$") }
                            )
                        }
                    }
                }
            }

            // Category
            Text(
                text = stringResource(R.string.category_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VaultCategory.entries.forEach { category ->
                    FilterChip(
                        selected = editorState.category == category,
                        onClick = { onUpdate { it.copy(category = category) } },
                        label = { Text(stringResource(category.labelRes())) }
                    )
                }
            }

            // Website
            OutlinedTextField(
                value = editorState.website,
                onValueChange = { value ->
                    onUpdate { it.copy(website = value) }
                },
                label = { Text(stringResource(R.string.field_website_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_website")
            )

            // Notes
            OutlinedTextField(
                value = editorState.notes,
                onValueChange = { value ->
                    onUpdate { it.copy(notes = value) }
                },
                label = { Text(stringResource(R.string.field_notes_label)) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_notes")
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = onSave,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("save_account_button")
            ) {
                Text(
                    text = stringResource(
                        if (editorState.isEditing) R.string.update else R.string.save
                    ),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
