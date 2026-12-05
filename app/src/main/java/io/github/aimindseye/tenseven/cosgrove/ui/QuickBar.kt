@file:Suppress("FunctionNaming") // Compose functions are named like types.

package io.github.aimindseye.tenseven.cosgrove.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.aimindseye.tenseven.cosgrove.core.AssistantText.t
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApp
import io.github.aimindseye.tenseven.cosgrove.core.TextRoute
import io.github.aimindseye.tenseven.cosgrove.platform.Recipient
import io.github.aimindseye.tenseven.cosgrove.ui.design.ActionButton
import io.github.aimindseye.tenseven.cosgrove.ui.design.ListRow
import io.github.aimindseye.tenseven.cosgrove.ui.design.Spacing

/** The quick bar's state: what is typed, who the text is for (once picked), and the contacts that match. */
class QuickState {
    var text by mutableStateOf("")
    var recipient by mutableStateOf<Recipient?>(null)
    var suggestions by mutableStateOf<List<Recipient>>(emptyList())
    var route by mutableStateOf(TextRoute.Draft)
    var app by mutableStateOf<MessagingApp?>(null)

    /** The name typed after @, while no recipient is picked; null when not choosing one. */
    val query: String? get() = if (recipient == null && text.startsWith("@")) text.drop(1).trim() else null
}

/** What the quick bar asks its activity to do. */
interface QuickActions {
    fun type(text: String)

    fun pick(recipient: Recipient)

    fun clearRecipient()

    fun submit()

    fun openCosgrove()

    fun dismiss()
}

/**
 * The bar the assist gesture opens over the current app: ask Cosgrove, or type @ and a name to text someone
 * from anywhere. Tapping outside the bar closes it. A text goes nowhere until Send is pressed.
 */
@Composable
fun QuickBar(
    state: QuickState,
    name: String,
    actions: QuickActions,
) {
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = actions::dismiss)
                .safeDrawingPadding()
                .imePadding(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(BAR_CORNER),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = BAR_ELEVATION,
            shadowElevation = BAR_ELEVATION,
            modifier = Modifier.fillMaxWidth().padding(Spacing.Md),
        ) {
            Column(Modifier.padding(Spacing.Md), verticalArrangement = Arrangement.spacedBy(Spacing.Xs)) {
                Suggestions(state, actions)
                InputRow(state, name, actions)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = actions::openCosgrove) { Text(t("quick_open", name)) }
                }
            }
        }
    }
}

@Composable
private fun Suggestions(
    state: QuickState,
    actions: QuickActions,
) {
    val query = state.query ?: return
    state.suggestions.forEach { found ->
        ListRow(title = found.name, subtitle = found.number, onClick = { actions.pick(found) })
    }
    if (query.isNotEmpty()) {
        ListRow(title = t("quick_try", query), onClick = { actions.pick(Recipient(query, query)) })
    }
}

@Composable
private fun InputRow(
    state: QuickState,
    name: String,
    actions: QuickActions,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.Xs)) {
        state.recipient?.let { RecipientChip(it, actions) }
        TextField(
            value = state.text,
            onValueChange = actions::type,
            placeholder = { Text(if (state.recipient == null) t("quick_hint", name) else t("quick_message_hint")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { actions.submit() }),
            colors =
                TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                ),
            modifier =
                Modifier
                    .weight(1f)
                    .focusRequester(focus)
                    .onPreviewKeyEvent { event ->
                        val removes =
                            event.type == KeyEventType.KeyDown && event.key == Key.Backspace &&
                                state.text.isEmpty() && state.recipient != null
                        if (removes) actions.clearRecipient()
                        removes
                    },
        )
        ActionButton(text = sendLabel(state), onClick = actions::submit)
    }
}

@Composable
private fun RecipientChip(
    recipient: Recipient,
    actions: QuickActions,
) {
    Surface(
        shape = RoundedCornerShape(BAR_CORNER),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = Spacing.Sm)) {
            Text(recipient.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            val remove = t("quick_remove")
            TextButton(
                onClick = actions::clearRecipient,
                modifier = Modifier.semantics { contentDescription = remove },
            ) {
                Text("×")
            }
        }
    }
}

/** Ask without a recipient; with one, "Send text" (sent from here) or "Open in <app>". */
private fun sendLabel(state: QuickState): String {
    val app = state.app
    return when {
        state.recipient == null -> t("send")
        state.route == TextRoute.SendHere || app == null -> t("sms_send")
        else -> t("sms_open_in", appName(app))
    }
}

private val BAR_CORNER = 24.dp
private val BAR_ELEVATION = 6.dp
