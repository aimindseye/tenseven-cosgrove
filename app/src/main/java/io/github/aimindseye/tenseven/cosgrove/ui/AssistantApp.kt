@file:Suppress("FunctionNaming") // Compose functions are named like types.

package io.github.aimindseye.tenseven.cosgrove.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import io.github.aimindseye.tenseven.cosgrove.core.AssistantText.t
import io.github.aimindseye.tenseven.cosgrove.core.ChatTurn
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApp
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApps
import io.github.aimindseye.tenseven.cosgrove.core.TextRoute
import io.github.aimindseye.tenseven.cosgrove.ui.design.ActionButton
import io.github.aimindseye.tenseven.cosgrove.ui.design.Spacing
import io.github.aimindseye.tenseven.cosgrove.ui.design.screenPadding

@Composable
fun AssistantApp(
    state: AssistantState,
    actions: AssistantActions,
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        if (state.showSettings) {
            AssistantSettingsScreen(state, actions)
        } else {
            ChatScreen(state, actions)
        }
    }
}

@Composable
private fun ChatScreen(
    state: AssistantState,
    actions: AssistantActions,
) {
    val name = state.settings.name
    val list = rememberLazyListState()
    LaunchedEffect(state.turns.size, state.busy, state.error) {
        list.animateScrollToItem(list.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
    }
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .screenPadding(),
        verticalArrangement = Arrangement.spacedBy(Spacing.Sm),
    ) {
        ChatHeader(name, canStartNew = !state.busy, onNew = state::newChat, onSettings = { state.showSettings = true })
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(Spacing.Sm),
        ) {
            item { Bubble(ChatTurn(fromOwner = false, text = t("greeting", name))) }
            if (state.settings.provider == null) {
                item { Note(t("setup_first"), onClick = { state.showSettings = true }) }
            }
            items(state.turns) { Bubble(it) }
            if (state.listening) item { Note(t("listening")) }
            if (state.busy) item { Note(t("thinking", name)) }
            state.error?.let { message -> item { Note(message, error = true) } }
        }
        state.pendingSms?.let { pending ->
            SmsCard(
                pending,
                canSend = state.textRoute == TextRoute.SendHere,
                appName = appName(state.textApp),
                actions = actions,
                onChoose = { state.pendingSms = pending.copy(chosen = it) },
            )
        }
        MessageBox(state, name, actions)
    }
}

/**
 * The text waiting for the owner: who it goes to, the words, and Send (only with Messages while Cosgrove is the
 * phone's assistant) or Open in the chosen messaging app. A contact with several numbers shows each one to pick
 * from. Nothing is sent
 * until a button is pressed, and none takes focus by itself, so an Enter typed while the card appears cannot press it.
 */
@Composable
private fun SmsCard(
    pending: PendingSms,
    canSend: Boolean,
    appName: String,
    actions: AssistantActions,
    onChoose: (Int) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(BUBBLE_CORNER),
        color = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(Spacing.Md), verticalArrangement = Arrangement.spacedBy(Spacing.Xs)) {
            val to = pending.recipient
            Text(t("sms_to", to.name, to.number), style = MaterialTheme.typography.titleSmall)
            Text(pending.action.body, style = MaterialTheme.typography.bodyLarge, maxLines = SMS_PREVIEW_LINES)
            if (pending.choices.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.Xs)) {
                    pending.choices.forEachIndexed { index, choice ->
                        TextButton(onClick = { onChoose(index) }) {
                            Text(
                                choice.number,
                                color =
                                    if (index == pending.chosen) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                            )
                        }
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.Sm),
            ) {
                val openIn = t("sms_open_in", appName)
                if (canSend) {
                    ActionButton(text = t("sms_send"), onClick = { actions.answerSms(SmsAnswer.Send) })
                    TextButton(onClick = { actions.answerSms(SmsAnswer.InApp) }) { Text(openIn) }
                } else {
                    ActionButton(text = openIn, onClick = { actions.answerSms(SmsAnswer.InApp) })
                }
                TextButton(onClick = { actions.answerSms(SmsAnswer.Cancel) }) { Text(t("sms_cancel")) }
            }
        }
    }
}

@Composable
private fun ChatHeader(
    name: String,
    canStartNew: Boolean,
    onNew: () -> Unit,
    onSettings: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CosgroveAvatar(Modifier.size(AVATAR_LARGE))
        Spacer(Modifier.size(Spacing.Md))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleLarge)
            Text(
                t("keys_hint"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TextButton(onClick = onNew, enabled = canStartNew) { Text(t("new_chat")) }
        TextButton(onClick = onSettings) { Text(t("settings")) }
    }
}

/** Enter sends; Shift+Enter is a new line; Space held in an empty box talks. */
@Composable
private fun MessageBox(
    state: AssistantState,
    name: String,
    actions: AssistantActions,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.Sm)) {
        OutlinedTextField(
            value = state.draft,
            onValueChange = { state.draft = it.take(MAX_MESSAGE) },
            placeholder = { Text(t("message_hint", name)) },
            maxLines = 4,
            modifier =
                Modifier.weight(1f).onPreviewKeyEvent { event ->
                    val native = event.nativeKeyEvent
                    val send = event.key == Key.Enter && !event.isShiftPressed
                    val talk = event.key == Key.Spacebar && (state.draft.isEmpty() || state.listening)
                    when {
                        send && event.type == KeyEventType.KeyDown -> actions.send(state.draft)
                        talk && event.type == KeyEventType.KeyDown && native.repeatCount == 0 -> actions.talkDown()
                        talk && event.type == KeyEventType.KeyUp -> actions.talkUp()
                    }
                    send || talk
                },
        )
        TalkButton(state.listening, actions)
        ActionButton(text = t("send"), onClick = { actions.send(state.draft) })
    }
}

/** Listens while pressed, like the Space key; a tap alone hears nothing. */
@Composable
private fun TalkButton(
    listening: Boolean,
    actions: AssistantActions,
) {
    Surface(
        shape = RoundedCornerShape(BUBBLE_CORNER),
        color = if (listening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
        contentColor =
            if (listening) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier.pointerInput(actions) {
                detectTapGestures(
                    onPress = {
                        actions.talkDown()
                        tryAwaitRelease()
                        actions.talkUp()
                    },
                )
            },
    ) {
        Text(t("talk"), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(Spacing.Md))
    }
}

@Composable
private fun Bubble(turn: ChatTurn) {
    val owner = turn.fromOwner
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (owner) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Top,
    ) {
        if (!owner) {
            CosgroveAvatar(Modifier.size(AVATAR_SMALL))
            Spacer(Modifier.size(Spacing.Sm))
        }
        Surface(
            shape = RoundedCornerShape(BUBBLE_CORNER),
            color = if (owner) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            contentColor =
                if (owner) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.widthIn(max = BUBBLE_MAX),
        ) {
            Text(turn.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(Spacing.Md))
        }
    }
}

@Composable
private fun Note(
    text: String,
    error: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    if (onClick == null) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    } else {
        TextButton(onClick = onClick) { Text(text, color = MaterialTheme.colorScheme.primary) }
    }
}

private val AVATAR_LARGE = 48.dp
private val AVATAR_SMALL = 28.dp
private val BUBBLE_CORNER = 14.dp
private val BUBBLE_MAX = 300.dp
private const val MAX_MESSAGE = 4_000
private const val SMS_PREVIEW_LINES = 6

/** Messages is named in the phone's language; other apps keep their own names. */
internal fun appName(app: MessagingApp): String = if (app == MessagingApps.MESSAGES) t("messages_app") else app.name
