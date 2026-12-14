package io.github.aimindseye.tenseven.cosgrove.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.ButlerAction
import io.github.aimindseye.tenseven.cosgrove.core.C1Result
import io.github.aimindseye.tenseven.cosgrove.core.ChatTurn
import io.github.aimindseye.tenseven.cosgrove.core.ConversationHistory
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApp
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApps
import io.github.aimindseye.tenseven.cosgrove.core.TextRoute
import io.github.aimindseye.tenseven.cosgrove.platform.Recipient

/** A text waiting for the owner on the confirm card: nothing is sent until they press Send. */
data class PendingSms(
    val action: ButlerAction.SendSms,
    val choices: List<Recipient>,
    val chosen: Int = 0,
) {
    val recipient: Recipient get() = choices[chosen.coerceIn(0, choices.lastIndex)]
}

/** The screen's state. The conversation lives here only: never written to storage. */
class AssistantState {
    var settings by mutableStateOf(AssistantSettings())
    var settingsSaveFailed by mutableStateOf(false)
    val turns = mutableStateListOf<ChatTurn>()
    val aiHistory = ConversationHistory()
    var draft by mutableStateOf("")
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var showSettings by mutableStateOf(false)
    var closeSettingsRequested by mutableStateOf(false)
    var connectionChecking by mutableStateOf(false)
    var connectionResult by mutableStateOf<C1Result?>(null)
    var testing by mutableStateOf(false)
    var testStatus by mutableStateOf<String?>(null)
    var models by mutableStateOf<List<String>>(emptyList())
    var responseStatus by mutableStateOf<String?>(null)
    var responseTesting by mutableStateOf(false)
    var responseVersion = 0L
        private set

    fun invalidateResponse() {
        responseVersion++
        responseStatus = null
        responseTesting = false
    }

    var catalogVersion = 0L
        private set

    fun invalidateCatalog() {
        catalogVersion++
        connectionChecking = false
        connectionResult = null
        invalidateResponse()
        models = emptyList()
        testStatus = null
        testing = false
    }

    var listening by mutableStateOf(false)
    var voiceReady by mutableStateOf(false)
    var voiceDownloading by mutableStateOf(false)
    var voiceStatus by mutableStateOf<String?>(null)
    var pendingSms by mutableStateOf<PendingSms?>(null)
    var isAssistant by mutableStateOf(false)

    /** Messages and the other messaging apps installed on the phone, for Settings. */
    var messagingApps by mutableStateOf(listOf(MessagingApps.MESSAGES))

    /** The app the waiting text goes to: the one the owner named for it, or the one chosen in Settings. */
    val textApp: MessagingApp get() = MessagingApps.byId(pendingSms?.action?.app ?: settings.messagingApp)

    val textRoute: TextRoute get() = MessagingApps.route(textApp, settings.sendAutomatically)

    fun newChat() {
        if (busy) return
        aiHistory.clear()
        turns.clear()
        draft = ""
        error = null
        pendingSms = null
    }
}
