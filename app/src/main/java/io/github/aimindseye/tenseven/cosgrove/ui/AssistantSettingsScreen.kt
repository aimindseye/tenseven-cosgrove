@file:Suppress("FunctionNaming") // Compose functions are named like types.

package io.github.aimindseye.tenseven.cosgrove.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import io.github.aimindseye.tenseven.cosgrove.core.Appearance
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.AssistantText.t
import io.github.aimindseye.tenseven.cosgrove.core.C1Stage
import io.github.aimindseye.tenseven.cosgrove.core.C1Status
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApps
import io.github.aimindseye.tenseven.cosgrove.core.Persona
import io.github.aimindseye.tenseven.cosgrove.core.SettingsPolicy
import io.github.aimindseye.tenseven.cosgrove.core.SpeechModel
import io.github.aimindseye.tenseven.cosgrove.core.SpeechModels
import io.github.aimindseye.tenseven.cosgrove.ui.design.ActionButton
import io.github.aimindseye.tenseven.cosgrove.ui.design.ListRow
import io.github.aimindseye.tenseven.cosgrove.ui.design.PageHeader
import io.github.aimindseye.tenseven.cosgrove.ui.design.SectionHeader
import io.github.aimindseye.tenseven.cosgrove.ui.design.Spacing
import io.github.aimindseye.tenseven.cosgrove.ui.design.screenPadding
import java.util.Locale

private enum class SettingsTab { AI, Voice, Actions, About }

private enum class AiPanel { Overview, Provider, Model, Result, Diagnostics }

/** Draft changes never reach the network until durably saved. */
private class SettingsEditor(
    initial: AssistantSettings,
) {
    var draft by mutableStateOf(initial)
    var tab by mutableStateOf(SettingsTab.AI)
    var panel by mutableStateOf(AiPanel.Overview)
    var confirmExit by mutableStateOf(false)

    fun edit(
        value: AssistantSettings,
        state: AssistantState,
    ) {
        if (value != draft) state.invalidateCatalog()
        draft = value
    }

    fun save(
        state: AssistantState,
        actions: AssistantActions,
    ) {
        val value = SettingsPolicy.normalized(draft)
        state.settingsSaveFailed = false
        actions.save(value)
        if (!state.settingsSaveFailed && state.settings == value) draft = state.settings
    }

    fun close(state: AssistantState) {
        if (draft != state.settings) {
            confirmExit = true
        } else {
            if (state.testing || state.responseTesting || state.connectionChecking) state.invalidateCatalog()
            state.showSettings = false
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun AssistantSettingsScreen(
    state: AssistantState,
    actions: AssistantActions,
) {
    val editor = remember { SettingsEditor(state.settings) }
    LaunchedEffect(state.settings.speechModel) {
        editor.draft = editor.draft.copy(speechModel = state.settings.speechModel)
    }
    LaunchedEffect(state.closeSettingsRequested) {
        if (state.closeSettingsRequested) {
            state.closeSettingsRequested = false
            editor.close(state)
        }
    }
    BackHandler {
        if (editor.tab == SettingsTab.AI && editor.panel != AiPanel.Overview) {
            editor.panel = AiPanel.Overview
        } else {
            editor.close(state)
        }
    }
    Surface(
        modifier = Modifier.fillMaxSize().semantics { testTagsAsResourceId = true },
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .imePadding()
                    .screenPadding(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PageHeader(t("settings"), modifier = Modifier.weight(1f))
                ActionButton(t("done"), Modifier.testTag("settings-done"), onClick = { editor.close(state) })
            }
            SettingsTabs(editor)
            SaveStatus(editor, state)
            SettingsPanels(editor, state, actions, Modifier.weight(1f))
            Box(Modifier.fillMaxWidth()) {
                SettingsFooter(editor, state, actions)
            }
        }
    }
    if (editor.confirmExit) ExitDialog(editor, state, actions)
}

/** Keep panel layout and scroll state in the same composition group. */
@Composable
private fun SettingsPanels(
    editor: SettingsEditor,
    state: AssistantState,
    actions: AssistantActions,
    modifier: Modifier,
) {
    Box(modifier.fillMaxWidth()) {
        key(editor.tab, editor.panel) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SettingsContent(editor, state, actions)
            }
        }
    }
}

@Composable
private fun SettingsFooter(
    editor: SettingsEditor,
    state: AssistantState,
    actions: AssistantActions,
) {
    val focus = LocalFocusManager.current
    val ai = editor.tab == SettingsTab.AI
    if (ai && editor.panel == AiPanel.Result) return
    if (ai && editor.panel == AiPanel.Overview && editor.draft.provider != null) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    focus.clearFocus()
                    editor.save(state, actions)
                    if (!state.settingsSaveFailed && editor.draft == state.settings) {
                        editor.panel = AiPanel.Result
                        actions.checkConnection(state.settings, "")
                    }
                },
                enabled = !state.busy && !state.connectionChecking && !state.testing && !state.responseTesting,
                modifier = Modifier.weight(2f).heightIn(min = Spacing.Xxxl).testTag("c1-save-test"),
            ) { Text("Save & test connection") }
            SaveSettingsButton(editor, state, actions, Modifier.weight(1f))
        }
    } else {
        SaveSettingsButton(editor, state, actions, Modifier.fillMaxWidth())
    }
}

@Composable
private fun SaveSettingsButton(
    editor: SettingsEditor,
    state: AssistantState,
    actions: AssistantActions,
    modifier: Modifier,
) {
    val focus = LocalFocusManager.current
    ActionButton(
        "Save settings",
        modifier.testTag("r643-save"),
        primary = false,
        onClick = {
            focus.clearFocus()
            editor.save(state, actions)
        },
    )
}

@Composable
private fun SettingsTabs(editor: SettingsEditor) {
    Row(modifier = Modifier.fillMaxWidth()) {
        SettingsTab.entries.forEach { tab ->
            TextButton(
                onClick = {
                    editor.tab = tab
                    editor.panel = AiPanel.Overview
                },
                modifier =
                    Modifier
                        .weight(1f)
                        .testTag("r643-tab-${tab.name}")
                        .semantics { selected = editor.tab == tab },
            ) {
                Text(
                    tab.name,
                    color =
                        if (editor.tab == tab) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
            }
        }
    }
}

@Composable
private fun SaveStatus(
    editor: SettingsEditor,
    state: AssistantState,
) {
    val text =
        when {
            state.settingsSaveFailed -> "Save failed — settings not confirmed"
            editor.draft != state.settings -> "Unsaved changes"
            else -> "Settings saved"
        }
    Text(
        text,
        modifier = Modifier.testTag("r643-save-status"),
        style = MaterialTheme.typography.labelMedium,
        color = if (state.settingsSaveFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SettingsContent(
    editor: SettingsEditor,
    state: AssistantState,
    actions: AssistantActions,
) {
    when (editor.tab) {
        SettingsTab.AI -> {
            AiSettings(editor, state, actions)
        }

        SettingsTab.Voice -> {
            VoiceSection(state, actions)
        }

        SettingsTab.Actions -> {
            AssistantRow(state, actions)
            TextsSection(state, editor.draft) { editor.edit(it, state) }
        }

        SettingsTab.About -> {
            AboutSettings(editor, state)
        }
    }
}

@Composable
private fun ExitDialog(
    editor: SettingsEditor,
    state: AssistantState,
    actions: AssistantActions,
) {
    AlertDialog(
        onDismissRequest = { editor.confirmExit = false },
        title = { Text("Unsaved changes") },
        text = { Text("Save your changes before leaving settings?") },
        confirmButton = {
            TextButton(onClick = {
                editor.save(state, actions)
                if (!state.settingsSaveFailed && editor.draft == state.settings) {
                    editor.confirmExit = false
                    editor.close(state)
                }
            }) { Text("Save and close") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { editor.confirmExit = false }) { Text("Cancel") }
                TextButton(onClick = {
                    editor.draft = state.settings
                    editor.confirmExit = false
                    editor.close(state)
                }) { Text("Discard") }
            }
        },
    )
}

@Composable
private fun AiSettings(
    editor: SettingsEditor,
    state: AssistantState,
    actions: AssistantActions,
) {
    if (editor.panel != AiPanel.Overview && editor.panel != AiPanel.Result) {
        ActionButton(
            "AI overview",
            Modifier.testTag("r643-overview"),
            primary = false,
            onClick = { editor.panel = AiPanel.Overview },
        )
    }
    when (editor.panel) {
        AiPanel.Overview -> AiOverview(editor, state, actions)
        AiPanel.Provider -> ProviderPanel(editor, state, actions)
        AiPanel.Model -> ModelPanel(editor, state, actions)
        AiPanel.Result -> ConnectionResultPanel(editor, state, actions)
        AiPanel.Diagnostics -> DiagnosticPanel(editor, state, actions)
    }
}

@Composable
private fun AiOverview(
    editor: SettingsEditor,
    state: AssistantState,
    actions: AssistantActions,
) {
    val provider = editor.draft.provider
    if (provider == null) {
        ProviderPanel(editor, state, actions)
        return
    }
    SectionHeader("AI provider")
    ListRow(
        providerLabel(provider),
        subtitle = if (provider.onOwnNetwork) "Your configured server" else "Hosted AI service",
        modifier = Modifier.testTag("r643-provider"),
        onClick = { editor.panel = AiPanel.Provider },
    )
    SectionHeader("Connection")
    ConnectionFields(editor.draft) { editor.edit(it, state) }
    SectionHeader("Model")
    ListRow(
        editor.draft.model.ifBlank { "Choose a model" },
        subtitle = "Discover, search or enter a model",
        modifier = Modifier.testTag("r643-model"),
        onClick = { editor.panel = AiPanel.Model },
    )
    Text(
        if (provider.onOwnNetwork) {
            "Requests go only to your saved server. No automatic fallback."
        } else {
            "Requests go to the entered server. Response tests may use API quota."
        },
        style = MaterialTheme.typography.bodySmall,
    )
    PrivacySetting(editor, state)
    if (editor.draft == state.settings) {
        state.connectionResult?.let { result ->
            Text(if (result.ready) "AI is ready" else result.detail, Modifier.testTag("c1-last-result"))
        }
    }
    ListRow(
        "Advanced diagnostics",
        subtitle = "Technical connection details",
        modifier = Modifier.testTag("r643-diagnostics"),
        onClick = { editor.panel = AiPanel.Diagnostics },
    )
}

@Composable
private fun PrivacySetting(
    editor: SettingsEditor,
    state: AssistantState,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text("Local only")
            Text(
                "Block hosted providers and non-local server addresses. No automatic fallback.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Switch(
            checked = editor.draft.localOnly,
            onCheckedChange = { editor.edit(editor.draft.copy(localOnly = it), state) },
            modifier = Modifier.testTag("local-only"),
        )
    }
}

@Composable
private fun ConnectionResultPanel(
    editor: SettingsEditor,
    state: AssistantState,
    actions: AssistantActions,
) {
    SectionHeader("AI connection")
    val result = state.connectionResult
    if (state.connectionChecking) {
        Text("Testing saved configuration…", Modifier.testTag("c1-checking"))
    } else if (result != null) {
        val heading =
            when {
                result.ready -> "AI is ready"
                result.stage == C1Stage.CatalogReady -> "Model available"
                else -> "Connection needs attention"
            }
        Text(heading, style = MaterialTheme.typography.titleMedium)
        Text(result.detail, Modifier.testTag("c1-result"))
        listOf(
            C1Stage.Connection to "Gateway / server connection",
            C1Stage.Authentication to "Authentication",
            C1Stage.Model to "Model availability",
            C1Stage.Response to "AI response",
        ).forEach { (step, label) ->
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f))
                Text(c1StatusLabel(result.status(step)), Modifier.testTag("c1-stage-${step.name}"))
            }
        }
        if (result.stage == C1Stage.Model && result.models.isNotEmpty()) {
            ActionButton(
                "Choose model",
                Modifier.testTag("c1-select-model"),
                onClick = { editor.panel = AiPanel.Model },
            )
        }
        if (result.modelPassed) {
            ManualResponseButton(
                enabled = editor.draft == state.settings && !state.settingsSaveFailed && !state.connectionChecking,
                onSubmit = { message -> actions.checkConnection(state.settings, message) },
            )
        }
        Text("Provider: " + (state.settings.provider?.let(::providerLabel) ?: "Not configured"))
        Text("Model: " + state.settings.model.ifBlank { "Not selected" })
    } else {
        Text("No current result. Return to AI settings to test.")
    }
    ActionButton(
        "Return to AI settings",
        Modifier.testTag("r643-overview"),
        primary = false,
        onClick = { editor.panel = AiPanel.Overview },
    )
}

@Composable
private fun ManualResponseButton(
    enabled: Boolean,
    onSubmit: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Button(
        onClick = { open = true },
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().testTag("manual-response"),
    ) { Text("Test AI response") }
    if (open) {
        ResponseMessageDialog(onDismiss = { open = false }, onSubmit = onSubmit)
    }
}

@Composable
private fun ResponseMessageDialog(
    onDismiss: () -> Unit,
    onSubmit: (String) -> Unit,
) {
    var message by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Test AI response") },
        text = {
            Column {
                Text("Only the message you enter is sent to the saved server. It may use provider quota.")
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text("Test message") },
                    modifier = Modifier.fillMaxWidth().testTag("response-message"),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = message.isNotBlank(),
                onClick = {
                    onDismiss()
                    onSubmit(message.trim())
                },
                modifier = Modifier.testTag("response-send"),
            ) { Text("Send test message") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun c1StatusLabel(status: C1Status): String =
    when (status) {
        C1Status.NotTested -> "Not tested"
        C1Status.Passed -> "Passed"
        C1Status.Failed -> "Failed"
        C1Status.NotRequired -> "Not required"
        C1Status.NeedsSelection -> "Select model"
    }

@Composable
private fun ProviderPanel(
    editor: SettingsEditor,
    state: AssistantState,
    actions: AssistantActions,
) {
    SectionHeader("Choose your AI")
    Text("Choose where Cosgrove processes your requests.")
    AssistantProvider.entries.sortedBy { !it.onOwnNetwork }.forEach { provider ->
        if (provider == AssistantProvider.Ollama) SectionHeader("Self-hosted")
        if (provider == AssistantProvider.OpenRouter) SectionHeader("Hosted providers")
        ListRow(
            title = providerLabel(provider),
            subtitle = providerDetail(provider),
            selected = editor.draft.provider == provider,
            onClick = {
                val stored = actions.providerSettings(provider) ?: state.settings.takeIf { it.provider == provider }
                editor.edit(SettingsPolicy.selectProvider(editor.draft, provider, stored), state)
                editor.panel = AiPanel.Overview
            },
        )
    }
}

@Composable
private fun ModelPanel(
    editor: SettingsEditor,
    state: AssistantState,
    actions: AssistantActions,
) {
    var picker by remember { mutableStateOf(false) }
    SectionHeader("Model")
    OutlinedTextField(
        value = editor.draft.model,
        onValueChange = { editor.edit(editor.draft.copy(model = it), state) },
        label = { Text(t("model")) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth().testTag("r643-model-value"),
    )
    DiscoverButton(editor, state, actions)
    state.testStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    state.models.singleOrNull()?.takeUnless { picker }?.let { model ->
        Text("Discovered: $model", Modifier.testTag("catalog-model-$model"))
    }
    ActionButton(
        "Choose model",
        Modifier.testTag("r643-choose-model"),
        primary = false,
        onClick = { picker = true },
    )
    if (picker) ModelPicker(editor, state) { picker = false }
}

@Composable
private fun DiscoverButton(
    editor: SettingsEditor,
    state: AssistantState,
    actions: AssistantActions,
) {
    val focus = LocalFocusManager.current
    val ready = editor.draft == state.settings && !state.settingsSaveFailed
    Button(
        onClick = {
            focus.clearFocus()
            actions.test(state.settings)
        },
        enabled = ready && !state.testing && !state.responseTesting && !state.connectionChecking,
        modifier = Modifier.fillMaxWidth().testTag("catalog-test"),
    ) { Text(if (state.testing) t("testing") else "Discover models") }
    if (!ready) Text("Save connection settings before discovering models.")
}

@Composable
private fun ModelPicker(
    editor: SettingsEditor,
    state: AssistantState,
    close: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(editor.draft.model) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Choose model") },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("Search models") }, singleLine = true)
                Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    state.models.filter { it.contains(query, ignoreCase = true) }.forEach { model ->
                        ListRow(
                            model,
                            Modifier.testTag("catalog-model-$model"),
                            selected = chosen == model,
                            onClick = { chosen = model },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    editor.edit(editor.draft.copy(model = chosen), state)
                    close()
                },
                enabled = chosen in state.models,
                modifier = Modifier.testTag("r643-use-model"),
            ) { Text("Use selected model") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}

@Composable
private fun DiagnosticPanel(
    editor: SettingsEditor,
    state: AssistantState,
    actions: AssistantActions,
) {
    SectionHeader("Diagnostics")
    Text("Tests use saved settings and only the message you enter.")
    Text("Active model: " + state.settings.model.ifBlank { "Not configured" })
    val idle = !state.testing && !state.connectionChecking && !state.responseTesting
    val ready = editor.draft == state.settings && !state.settingsSaveFailed && idle
    var open by remember { mutableStateOf(false) }
    Button(
        onClick = { open = true },
        enabled = ready,
        modifier = Modifier.fillMaxWidth().testTag("r641-test-response"),
    ) { Text(if (state.responseTesting) "Testing AI response…" else "Test AI Response") }
    if (open) {
        ResponseMessageDialog(
            onDismiss = { open = false },
            onSubmit = { message -> actions.testResponse(state.settings, message) },
        )
    }
    if (!ready) Text("Save settings before testing.")
    state.responseStatus?.let { Text(it, modifier = Modifier.testTag("r641-response-result")) }
    ActionButton("Reset test status", primary = false, onClick = { state.invalidateCatalog() })
}

@Composable
private fun AboutSettings(
    editor: SettingsEditor,
    state: AssistantState,
) {
    OutlinedTextField(
        value = editor.draft.name,
        onValueChange = { editor.edit(editor.draft.copy(name = it.take(Persona.MAX_NAME)), state) },
        label = { Text(t("name")) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    SectionHeader(t("appearance"))
    ListRow(
        t("appearance_phone"),
        subtitle = t("appearance_phone_detail"),
        selected = editor.draft.appearance == Appearance.Phone,
        onClick = { editor.edit(editor.draft.copy(appearance = Appearance.Phone), state) },
    )
    ListRow(
        t("appearance_tenseven"),
        selected = editor.draft.appearance == Appearance.TenSeven,
        onClick = { editor.edit(editor.draft.copy(appearance = Appearance.TenSeven), state) },
    )
    Text(t("privacy_note"), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun VoiceSection(
    state: AssistantState,
    actions: AssistantActions,
) {
    SectionHeader(t("voice"))
    Text(t("voice_detail"), style = MaterialTheme.typography.bodyMedium)
    SpeechModels.ALL.forEach { model ->
        ListRow(
            title = model.name,
            subtitle = voiceSubtitle(model),
            selected = state.settings.speechModel == model.id,
            onClick = { actions.chooseVoice(model.id) },
        )
    }
    val chosen = SpeechModels.byId(state.settings.speechModel)
    when {
        state.voiceDownloading -> {
            Unit
        }

        state.voiceReady -> {
            ActionButton(text = t("voice_remove"), primary = false, onClick = actions::removeVoice)
        }

        else -> {
            ActionButton(
                text = t("voice_download", chosen.megabytes.toString()),
                onClick = actions::downloadVoice,
            )
        }
    }
    val status = state.voiceStatus ?: if (state.voiceReady) t("voice_ready") else null
    status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun ConnectionFields(
    edited: AssistantSettings,
    onChange: (AssistantSettings) -> Unit,
) {
    val provider = edited.provider ?: return
    if (SettingsPolicy.hasAddress(provider)) {
        OutlinedTextField(
            value = edited.address,
            onValueChange = { value ->
                val address = value.trim()
                if (address != edited.address) onChange(edited.copy(address = address, apiKey = ""))
            },
            label = { Text(t("address")) },
            placeholder = { Text(t("address_hint")) },
            supportingText =
                if (provider == AssistantProvider.Ollama) ({ Text(t("ollama_address_detail")) }) else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth().testTag("r643-endpoint"),
        )
    }
    if (SettingsPolicy.hasKey(provider)) {
        val keyLabel = if (provider == AssistantProvider.Custom) "API key (if required)" else t("api_key")
        OutlinedTextField(
            value = edited.apiKey,
            onValueChange = { onChange(edited.copy(apiKey = it.trim())) },
            label = { Text(keyLabel) },
            placeholder = { Text(t("api_key_hint")) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth().testTag("c1-api-key"),
        )
    }
}

/** "154 MB · English, Deutsch, español, français" */
private fun voiceSubtitle(model: SpeechModel): String {
    val names =
        model.languages.joinToString(", ") {
            Locale.forLanguageTag(it).let { locale -> locale.getDisplayLanguage(locale) }
        }
    return t("voice_languages", model.megabytes.toString(), names)
}

private fun providerLabel(provider: AssistantProvider): String =
    when (provider) {
        AssistantProvider.Ollama -> t("provider_ollama")
        AssistantProvider.Custom -> "Custom server"
        else -> provider.name
    }

private fun providerDetail(provider: AssistantProvider): String =
    when (provider) {
        AssistantProvider.Ollama -> t("provider_ollama_detail")
        AssistantProvider.Custom -> t("provider_custom_detail")
        else -> t("provider_hosted_detail", provider.company)
    }

/** Which app prepared texts go to, and whether Send sends from Cosgrove (Messages, as the assistant). */
@Composable
private fun TextsSection(
    state: AssistantState,
    edited: AssistantSettings,
    onChange: (AssistantSettings) -> Unit,
) {
    SectionHeader(t("texts"))
    Text(t("texts_detail"), style = MaterialTheme.typography.bodyMedium)
    state.messagingApps.forEach { app ->
        ListRow(
            title = appName(app),
            selected = MessagingApps.byId(edited.messagingApp) == app,
            onClick = { onChange(edited.copy(messagingApp = app.id)) },
        )
    }
    if (MessagingApps.byId(edited.messagingApp) == MessagingApps.MESSAGES) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(t("send_automatically"), style = MaterialTheme.typography.bodyLarge)
                Text(
                    t("send_automatically_detail"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = edited.sendAutomatically,
                onCheckedChange = { onChange(edited.copy(sendAutomatically = it)) },
            )
        }
    }
}

/** As the phone's digital assistant, the assist gesture opens Cosgrove's quick bar; this says so. */
@Composable
private fun AssistantRow(
    state: AssistantState,
    actions: AssistantActions,
) {
    SectionHeader(t("assistant"))
    Text(
        if (state.isAssistant) t("assistant_on") else t("assistant_hint"),
        style = MaterialTheme.typography.bodyMedium,
    )
    if (!state.isAssistant) {
        ActionButton(text = t("assistant_choose"), primary = false, onClick = actions::chooseAssistant)
    }
}
