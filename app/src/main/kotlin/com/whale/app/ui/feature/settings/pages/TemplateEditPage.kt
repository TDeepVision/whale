// Adapted from Seal (GPL-3.0), https://github.com/JunkFood02/Seal
package com.whale.app.ui.feature.settings.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.whale.app.R
import com.whale.app.data.db.CommandTemplateEntity
import com.whale.app.ui.components.BackButton
import com.whale.app.ui.components.monospaceStyle
import kotlinx.coroutines.launch

/** Edits the template [templateId]; 0 makes a new one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateEditPage(templateId: Long, onNavigateBack: () -> Unit, viewModel: CommandTemplatesViewModel = hiltViewModel()) {
    // Saved with the page, so typed text survives a rotation; the stored template is read only once.
    var loaded by rememberSaveable { mutableStateOf(templateId == 0L) }
    var savedName by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var command by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(templateId) {
        if (loaded) return@LaunchedEffect
        viewModel.find(templateId)?.let {
            savedName = it.name
            name = it.name
            command = it.template
        }
        loaded = true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (templateId == 0L) stringResource(R.string.pref_new_template) else stringResource(R.string.pref_edit_template, savedName),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = { BackButton(onNavigateBack) },
                actions = {
                    TextButton(
                        enabled = loaded && name.isNotBlank(),
                        onClick = {
                            scope.launch {
                                viewModel.save(CommandTemplateEntity(id = templateId, name = name, template = command))
                                onNavigateBack()
                            }
                        },
                    ) { Text(stringResource(R.string.action_save)) }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.pref_template_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                value = command,
                onValueChange = { command = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.pref_custom_command_template)) },
                supportingText = { Text(stringResource(R.string.pref_edit_template_desc)) },
                textStyle = monospaceStyle(),
                minLines = 6,
                maxLines = 12,
            )
        }
    }
}
