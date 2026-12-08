@file:Suppress("FunctionNaming") // Compose functions are named like types.

package io.github.aimindseye.tenseven.cosgrove.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import io.github.aimindseye.tenseven.cosgrove.core.Appearance
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.AssistantText.t
import io.github.aimindseye.tenseven.cosgrove.core.CatalogChoice
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApps
import io.github.aimindseye.tenseven.cosgrove.core.Persona
import io.github.aimindseye.tenseven.cosgrove.core.SpeechModel
import io.github.aimindseye.tenseven.cosgrove.core.SpeechModels
import io.github.aimindseye.tenseven.cosgrove.ui.design.ActionButton
import io.github.aimindseye.tenseven.cosgrove.ui.design.ListRow
import io.github.aimindseye.tenseven.cosgrove.ui.design.PageHeader
import io.github.aimindseye.tenseven.cosgrove.ui.design.ScrollableScreen
import io.github.aimindseye.tenseven.cosgrove.ui.design.SectionHeader
import java.util.Locale

/** Name, where answers come from, and the model. Saved on Done and on Back. */
@Suppress("LongMethod") // One form, read top to bottom.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AssistantSettingsScreen(
    state: AssistantState,
    actions: AssistantActions,
) {
    var edited by remember { mutableStateOf(state.settings) }
    val resultPosition = remember { BringIntoViewRequester() }
    val focus = LocalFocusManager.current
    LaunchedEffect(state.models) {
        if (state.models.isNotEmpty()) {
            edited = edited.copy(model = CatalogChoice.resolve(edited.model, state.models))
            if (state.models.size == 1) {
                withFrameNanos { }
                resultPosition.bringIntoView()
            }
        }
    }
    val close = {
        actions.save(
            edited.copy(
                name = Persona.cleanName(edited.name),
                model = CatalogChoice.resolve(edited.model, state.models),
            ),
        )
        state.invalidateCatalog()
        state.showSettings = false
    }
    BackHandler(onBack = close)
    ScrollableScreen {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PageHeader(title = t("settings"), modifier = Modifier.weight(1f))
            ActionButton(text = t("done"), modifier = Modifier.testTag("settings-done"), onClick = close)
        }
        OutlinedTextField(
            value = edited.name,
            onValueChange = { edited = edited.copy(name = it.take(Persona.MAX_NAME)) },
            label = { Text(t("name")) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        SectionHeader(t("appearance"))
        ListRow(
            title = t("appearance_phone"),
            subtitle = t("appearance_phone_detail"),
            selected = edited.appearance == Appearance.Phone,
            onClick = { edited = edited.copy(appearance = Appearance.Phone) },
        )
        ListRow(
            title = t("appearance_tenseven"),
            selected = edited.appearance == Appearance.TenSeven,
            onClick = { edited = edited.copy(appearance = Appearance.TenSeven) },
        )
        AssistantRow(state, actions)
        TextsSection(state, edited) { edited = it }
        SectionHeader(t("provider"))
        AssistantProvider.entries.forEach { provider ->
            ListRow(
                title = providerLabel(provider),
                subtitle = providerDetail(provider),
                selected = edited.provider == provider,
                onClick = {
                    edited = edited.copy(provider = provider, model = "")
                    state.invalidateCatalog()
                },
            )
        }
        ConnectionFields(edited) {
            if (edited.address != it.address || edited.apiKey != it.apiKey) state.invalidateCatalog()
            edited = it
        }
        SectionHeader(t("model"))
        OutlinedTextField(
            value = edited.model,
            onValueChange = {
                state.invalidateResponse()
                edited = edited.copy(model = it.trim())
            },
            label = { Text(t("model")) },
            supportingText = if (edited.model.isBlank()) ({ Text(t("model_none")) }) else null,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        ActionButton(
            text = if (state.testing) t("testing") else t("test_connection"),
            modifier = Modifier.testTag("catalog-test"),
            onClick = {
                focus.clearFocus()
                actions.test(edited)
            },
        )
        Column(modifier = Modifier.fillMaxWidth().bringIntoViewRequester(resultPosition)) {
            state.testStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            state.models.forEach { model ->
                ListRow(
                    title = model,
                    modifier = Modifier.testTag("catalog-model-$model"),
                    selected = edited.model == model,
                    onClick = {
                        state.invalidateResponse()
                        edited = edited.copy(model = model)
                    },
                )
            }
        }
        PilotResponseSection(state, edited, actions) { focus.clearFocus() }
        VoiceSection(state, actions)
        Text(
            t("privacy_note"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PilotResponseSection(
    state: AssistantState,
    edited: AssistantSettings,
    actions: AssistantActions,
    clearFocus: () -> Unit,
) {
    if (edited.provider != AssistantProvider.Custom) return
    ActionButton(
        text = if (state.responseTesting) "Testing AI response…" else "Test AI Response",
        modifier = Modifier.testTag("r641-test-response"),
        onClick = {
            clearFocus()
            if (!state.testing && !state.responseTesting) {
                actions.testResponse(edited.copy(model = CatalogChoice.resolve(edited.model, state.models)))
            }
        },
    )
    state.responseStatus?.let { Text(it, modifier = Modifier.testTag("r641-response-result")) }
    Text(
        "Uses built-in synthetic text only. No conversation history is sent.",
        style = MaterialTheme.typography.bodySmall,
    )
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
    if (provider.onOwnNetwork) {
        OutlinedTextField(
            value = edited.address,
            onValueChange = { onChange(edited.copy(address = it.trim())) },
            label = { Text(t("address")) },
            placeholder = { Text(t("address_hint")) },
            supportingText =
                if (provider == AssistantProvider.Ollama) ({ Text(t("ollama_address_detail")) }) else null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (provider.needsKey || provider == AssistantProvider.Custom) {
        OutlinedTextField(
            value = edited.apiKey,
            onValueChange = { onChange(edited.copy(apiKey = it.trim())) },
            label = { Text(t("api_key")) },
            placeholder = { Text(t("api_key_hint")) },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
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
        AssistantProvider.Custom -> t("provider_custom")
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
