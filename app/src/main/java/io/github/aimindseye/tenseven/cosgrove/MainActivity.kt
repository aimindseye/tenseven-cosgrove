package io.github.aimindseye.tenseven.cosgrove

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import io.github.aimindseye.tenseven.cosgrove.core.AskPlan
import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.AssistantText.t
import io.github.aimindseye.tenseven.cosgrove.core.Butler
import io.github.aimindseye.tenseven.cosgrove.core.ButlerAction
import io.github.aimindseye.tenseven.cosgrove.core.C1Access
import io.github.aimindseye.tenseven.cosgrove.core.ChatProtocol
import io.github.aimindseye.tenseven.cosgrove.core.ChatReply
import io.github.aimindseye.tenseven.cosgrove.core.ChatTurn
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApps
import io.github.aimindseye.tenseven.cosgrove.core.PhoneCommand
import io.github.aimindseye.tenseven.cosgrove.core.PhoneCommands
import io.github.aimindseye.tenseven.cosgrove.core.PilotDiagnostic
import io.github.aimindseye.tenseven.cosgrove.core.Speech
import io.github.aimindseye.tenseven.cosgrove.core.SpeechEngine
import io.github.aimindseye.tenseven.cosgrove.core.SpeechModels
import io.github.aimindseye.tenseven.cosgrove.core.Talk
import io.github.aimindseye.tenseven.cosgrove.core.TextRoute
import io.github.aimindseye.tenseven.cosgrove.platform.AssistantClient
import io.github.aimindseye.tenseven.cosgrove.platform.AssistantStore
import io.github.aimindseye.tenseven.cosgrove.platform.C1Diagnostics
import io.github.aimindseye.tenseven.cosgrove.platform.C1Transport
import io.github.aimindseye.tenseven.cosgrove.platform.CallResult
import io.github.aimindseye.tenseven.cosgrove.platform.DiagnosticOutcome
import io.github.aimindseye.tenseven.cosgrove.platform.HoldToTalk
import io.github.aimindseye.tenseven.cosgrove.platform.MessagingHandoff
import io.github.aimindseye.tenseven.cosgrove.platform.PhoneActions
import io.github.aimindseye.tenseven.cosgrove.platform.PhoneCommandRunner
import io.github.aimindseye.tenseven.cosgrove.platform.SherpaTalk
import io.github.aimindseye.tenseven.cosgrove.platform.SmsResult
import io.github.aimindseye.tenseven.cosgrove.platform.SpeechModelFiles
import io.github.aimindseye.tenseven.cosgrove.ui.AssistantActions
import io.github.aimindseye.tenseven.cosgrove.ui.AssistantApp
import io.github.aimindseye.tenseven.cosgrove.ui.AssistantState
import io.github.aimindseye.tenseven.cosgrove.ui.PendingSms
import io.github.aimindseye.tenseven.cosgrove.ui.SmsAnswer
import io.github.aimindseye.tenseven.cosgrove.ui.design.CosgroveTheme
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Cosgrove, an AI assistant: a chat with a language model on the owner's own server (Ollama)
 * or a hosted provider under their own key. He answers, and he can prepare a text message
 * ("text Anna: running late", or the model's SEND_SMS line); the owner confirms each one. Sent from here only
 * with the owner's SEND_SMS permission when Messages is the chosen app; otherwise it opens in the chosen app.
 */
class MainActivity : ComponentActivity() {
    private val store by lazy { AssistantStore(this) }
    private val state = AssistantState()
    private val network: ExecutorService = Executors.newSingleThreadExecutor()
    private val speechWorker: ExecutorService = Executors.newSingleThreadExecutor()
    private var talk: Talk? = null
    private var talkModel: String? = null
    private val askMicrophone =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) state.error = t("voice_permission")
        }
    private val phone by lazy { PhoneActions(this) }
    private val handoff by lazy { MessagingHandoff(this) }
    private val commands by lazy { PhoneCommandRunner(this, phone) }
    private val phoneWorker: ExecutorService = Executors.newSingleThreadExecutor()
    private var waitingCommand: PhoneCommand? = null
    private val askPhone =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
            val command = waitingCommand
            waitingCommand = null
            if (command != null) {
                if (results.values.all { it }) runCommand(command) else reply(t(commands.deniedKey(command)))
            }
        }
    private var waitingForContacts: ButlerAction.SendSms? = null
    private var waitingForSpoken: String? = null
    private val askContacts =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val action = waitingForContacts
            waitingForContacts = null
            val spoken = waitingForSpoken
            waitingForSpoken = null
            when {
                spoken != null && granted -> {
                    send(spoken)
                }

                action == null -> {
                    Unit
                }

                granted -> {
                    prepareSms(action)
                }

                else -> {
                    state.error = t("sms_contacts_permission")
                }
            }
        }

    private val askSendSms =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                sendSms()
            } else {
                state.error = t("sms_send_permission")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        state.settings = store.load()
        state.voiceReady = speechFiles().ready
        val actions = Actions()
        setContent {
            CosgroveTheme(window = window, appearance = state.settings.appearance) {
                AssistantApp(state, actions)
            }
        }
        if (savedInstanceState == null) handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        state.isAssistant = phone.isAssistant()
        state.messagingApps = handoff.installed()
    }

    /** Leaving the screen lets go of the microphone at once. */
    override fun onPause() {
        talkUp()
        super.onPause()
    }

    override fun onDestroy() {
        talk?.close()
        network.shutdownNow()
        speechWorker.shutdown()
        phoneWorker.shutdown()
        super.onDestroy()
    }

    /** Shared text waits in the message box; a question sent with [ACTION_ASK] is asked at once. */
    private fun handleIntent(intent: Intent?) {
        val text =
            intent
                ?.getStringExtra(Intent.EXTRA_TEXT)
                ?.trim()
                ?.take(MAX_SHARED)
                ?.ifEmpty { null } ?: return
        when (intent.action) {
            ACTION_ASK -> send(text)
            Intent.ACTION_SEND -> state.draft = text
        }
    }

    /** Menu opens and closes Settings; it reaches here only when no field used it. */
    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent,
    ): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU && event.repeatCount == 0) {
            if (state.showSettings) state.closeSettingsRequested = true else state.showSettings = true
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun send(text: String) {
        val question = text.trim()
        val handled = question.isEmpty() || state.busy || typedText(question)
        if (handled || phoneCommand(question)) return
        val turns = state.turns + ChatTurn(fromOwner = true, text = question)
        when (val plan = AskPlan.chat(state.settings, turns)) {
            is AskPlan.Blocked -> {
                // No model yet: a spoken "text Anna on WhatsApp running late" still works without one.
                if (!spokenText(question)) {
                    state.draft = question
                    state.error = t(plan.key)
                }
            }

            is AskPlan.Send -> {
                state.turns.add(turns.last())
                state.draft = ""
                state.error = null
                state.busy = true
                val selected = state.settings
                network.execute {
                    val result = C1Transport.chat(selected, plan.body)
                    runOnUiThread { answered(result) }
                }
            }
        }
    }

    private fun answered(result: CallResult) {
        state.busy = false
        val reply = if (result is CallResult.Ok) ChatProtocol.reply(result.body) else null
        if (reply is ChatReply.Text) {
            val proposed = Butler.proposed(reply.text)
            if (proposed == null) {
                state.turns.add(ChatTurn(fromOwner = false, text = reply.text))
            } else {
                prepareSms(proposed)
            }
        } else {
            state.error = failure(result, reply)
        }
    }

    /** Contacts, texts, the calendar, alarms and timers are answered on the phone, with or without a model. */
    private fun phoneCommand(question: String): Boolean {
        val command = PhoneCommands.parse(question) ?: return false
        state.turns.add(ChatTurn(fromOwner = true, text = question))
        state.draft = ""
        state.error = null
        runCommand(command)
        return true
    }

    private fun runCommand(command: PhoneCommand) {
        val missing = commands.missing(command)
        if (missing.isNotEmpty()) {
            waitingCommand = command
            askPhone.launch(missing.toTypedArray())
        } else {
            phoneWorker.execute {
                val answer = commands.answer(command)
                runOnUiThread { reply(answer) }
            }
        }
    }

    private fun reply(text: String) {
        state.turns.add(ChatTurn(fromOwner = false, text = text))
    }

    /** "text Anna: running late" needs no model, so it works offline and before setup. */
    private fun typedText(question: String): Boolean {
        val action = Butler.typed(question)
        if (action != null) startText(question, action)
        return action != null
    }

    /** Reads [question] as a text without a colon, keeping the first reading whose name is a contact or a number. */
    private fun spokenText(question: String): Boolean {
        val readings = Butler.spoken(question)
        val needsContacts =
            readings.isNotEmpty() && !phone.canReadContacts() && readings.none { Butler.isNumber(it.to) }
        if (needsContacts) {
            waitingForSpoken = question
            askContacts.launch(Manifest.permission.READ_CONTACTS)
        }
        val action = if (needsContacts) null else readings.firstOrNull { phone.recipients(it.to).isNotEmpty() }
        action?.let { startText(question, it) }
        return needsContacts || action != null
    }

    private fun startText(
        question: String,
        action: ButlerAction.SendSms,
    ) {
        state.turns.add(ChatTurn(fromOwner = true, text = question))
        state.draft = ""
        state.error = null
        prepareSms(action)
    }

    /** Finds who [action] is for and shows the confirm card; nothing is sent from here. */
    private fun prepareSms(action: ButlerAction.SendSms) {
        if (!Butler.isNumber(action.to) && !phone.canReadContacts()) {
            waitingForContacts = action
            askContacts.launch(Manifest.permission.READ_CONTACTS)
            return
        }
        val choices = phone.recipients(action.to)
        if (choices.isEmpty()) {
            state.turns.add(ChatTurn(fromOwner = false, text = t("sms_no_contact", action.to)))
            return
        }
        // An app the owner named but that is not installed falls back to the one chosen in Settings.
        val named = action.app?.let(MessagingApps::byId)
        val usable = if (named == null || handoff.isInstalled(named)) action else action.copy(app = null)
        state.pendingSms = PendingSms(usable, choices)
        state.turns.add(ChatTurn(fromOwner = false, text = t("sms_ready", choices.first().name)))
    }

    /** The owner pressed Send on the confirm card: sent from here with Messages, otherwise the chosen app opens. */
    private fun sendSms() {
        val pending = state.pendingSms ?: return
        when {
            state.textRoute != TextRoute.SendHere -> smsInApp()
            !phone.canSendSms() -> askSendSms.launch(Manifest.permission.SEND_SMS)
            else -> sendConfirmed(pending)
        }
    }

    private fun sendConfirmed(pending: PendingSms) {
        val to = pending.recipient
        state.pendingSms = null
        when (phone.sendSms(to.number, pending.action.body)) {
            SmsResult.Sent -> {
                state.turns.add(ChatTurn(fromOwner = false, text = t("sms_sent", to.name)))
            }

            SmsResult.NoSim, SmsResult.NotAllowed, SmsResult.Failed -> {
                phone.draftInMessages(to.number, pending.action.body)
                state.turns.add(ChatTurn(fromOwner = false, text = t("sms_draft")))
            }
        }
    }

    private fun smsInApp() {
        val pending = state.pendingSms ?: return
        state.pendingSms = null
        if (!handoff.open(state.textApp, pending.recipient.number, pending.action.body)) {
            state.error = t("sms_no_app")
        }
    }

    private fun cancelSms() {
        if (state.pendingSms == null) return
        state.pendingSms = null
        state.turns.add(ChatTurn(fromOwner = false, text = t("sms_cancelled")))
    }

    private fun testingBlocked(settings: AssistantSettings): Boolean {
        val saved = settings == state.settings && !state.settingsSaveFailed
        return !saved || state.testing || state.responseTesting || state.connectionChecking
    }

    private fun test(settings: AssistantSettings) {
        if (testingBlocked(settings)) return
        state.invalidateCatalog()
        val version = state.catalogVersion
        when (val plan = AskPlan.target(settings)) {
            is AskPlan.Blocked -> {
                state.testStatus = t(plan.key)
            }

            is AskPlan.Send -> {
                state.testing = true
                state.testStatus = t("testing")
                network.execute {
                    val result = C1Transport.models(settings)
                    runOnUiThread { if (state.catalogVersion == version) tested(result) }
                }
            }
        }
    }

    private fun tested(result: CallResult) {
        state.testing = false
        val models = if (result is CallResult.Ok) ChatProtocol.models(result.body) else emptyList()
        state.models = models
        state.testStatus =
            when {
                models.isNotEmpty() -> t("models_found", models.size.toString())
                result is CallResult.Ok -> t("no_models")
                else -> failure(result, null)
            }
    }

    private fun testResponse(settings: AssistantSettings) {
        if (testingBlocked(settings)) return
        val plan =
            AskPlan.chat(
                settings.copy(name = AssistantSettings.DEFAULT_NAME),
                listOf(ChatTurn(true, PilotDiagnostic.QUESTION)),
            )
        if (settings.provider != AssistantProvider.Custom || plan !is AskPlan.Send ||
            !PilotDiagnostic.allowed(plan.base, settings.apiKey)
        ) {
            state.responseStatus = "Select a saved private Tailscale HTTPS gateway and model."
            return
        }
        val version = state.responseVersion
        state.responseTesting = true
        state.responseStatus = "Testing synthetic text…"
        network.execute {
            val result = AssistantClient.diagnosticChat(plan.base, settings.apiKey, plan.body)
            runOnUiThread {
                if (state.responseVersion == version) {
                    state.responseTesting = false
                    state.responseStatus = DiagnosticOutcome.message(result)
                }
            }
        }
    }

    private fun checkConnection(settings: AssistantSettings) {
        if (testingBlocked(settings) || state.busy) return
        state.invalidateCatalog()
        val version = state.catalogVersion
        if (AskPlan.target(settings) is AskPlan.Blocked) {
            state.connectionResult = C1Diagnostics.setupFailure()
            return
        }
        state.connectionChecking = true
        network.execute {
            val result = C1Diagnostics.run(settings)
            runOnUiThread {
                if (state.catalogVersion == version) {
                    state.connectionChecking = false
                    state.connectionResult = result
                    state.models = result.models
                }
            }
        }
    }

    private fun save(settings: AssistantSettings) {
        val changed = C1Access.changedConnection(state.settings, settings)
        if (changed && state.busy) {
            state.settingsSaveFailed = true
            return
        }
        state.settingsSaveFailed = !store.save(settings)
        if (!state.settingsSaveFailed) {
            if (changed) {
                state.newChat()
                state.draft = ""
            }
            state.settings = settings
        }
    }

    private fun talkDown() {
        when {
            state.listening || state.busy -> {
                Unit
            }

            !speechFiles().ready -> {
                state.error = t("voice_missing")
            }

            checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED -> {
                askMicrophone.launch(Manifest.permission.RECORD_AUDIO)
            }

            else -> {
                state.error = null
                state.listening = true
                talkFor().start()
            }
        }
    }

    /** The chosen speech model's files. */
    private fun speechFiles() = SpeechModelFiles(this, SpeechModels.byId(state.settings.speechModel))

    /** The recognizer for the chosen model; a different model gets a new one. */
    private fun talkFor(): Talk {
        val files = speechFiles()
        talk?.let { if (talkModel == files.model.id) return it }
        closeTalk()
        val made =
            when (files.model.engine) {
                SpeechEngine.Vosk -> HoldToTalk(files, speechWorker, ::heard)
                SpeechEngine.Sherpa -> SherpaTalk(files, speechWorker, ::heard)
            }
        talk = made
        talkModel = files.model.id
        return made
    }

    private fun closeTalk() {
        talk?.close()
        talk = null
        talkModel = null
    }

    private fun chooseVoice(id: String) {
        if (state.voiceDownloading || state.listening) return
        closeTalk()
        save(state.settings.copy(speechModel = SpeechModels.byId(id).id))
        state.voiceReady = speechFiles().ready
        state.voiceStatus = null
    }

    private fun talkUp() {
        if (!state.listening) return
        state.listening = false
        talk?.stop()
    }

    /** The words wait in the message box; the owner reads them and sends. */
    private fun heard(text: String) {
        state.listening = false
        if (text.isEmpty()) {
            state.error = t("voice_nothing")
        } else {
            state.draft = Speech.appendToDraft(state.draft, text)
        }
    }

    private fun downloadVoice() {
        if (state.voiceDownloading) return
        val files = speechFiles()
        state.voiceDownloading = true
        state.voiceStatus = t("voice_downloading")
        speechWorker.execute {
            val ok = files.download()
            runOnUiThread {
                state.voiceDownloading = false
                state.voiceReady = ok
                state.voiceStatus = if (ok) t("voice_ready") else t("voice_failed")
            }
        }
    }

    private fun removeVoice() {
        if (state.voiceDownloading || state.listening) return
        val files = speechFiles()
        closeTalk()
        speechWorker.execute { files.remove() }
        state.voiceReady = false
        state.voiceStatus = null
    }

    private fun failure(
        result: CallResult,
        reply: ChatReply?,
    ): String =
        when (result) {
            is CallResult.Ok -> t("error_server", (reply as? ChatReply.Failed)?.message ?: "?")
            is CallResult.HttpError -> t("error_server", result.message)
            CallResult.Unreachable -> t("error_unreachable")
            CallResult.Timeout -> t("error_timeout")
        }

    /** The screens' requests, answered by the activity's own steps. */
    private inner class Actions : AssistantActions {
        override fun send(text: String) = this@MainActivity.send(text)

        override fun test(settings: AssistantSettings) = this@MainActivity.test(settings)

        override val checkConnection: (AssistantSettings) -> Unit = this@MainActivity::checkConnection

        override val testResponse: (AssistantSettings) -> Unit = this@MainActivity::testResponse

        override val providerSettings: (AssistantProvider) -> AssistantSettings? = { store.loadProvider(it) }

        override fun save(settings: AssistantSettings) = this@MainActivity.save(settings)

        override fun talkDown() = this@MainActivity.talkDown()

        override fun talkUp() = this@MainActivity.talkUp()

        override fun downloadVoice() = this@MainActivity.downloadVoice()

        override fun removeVoice() = this@MainActivity.removeVoice()

        override fun chooseVoice(id: String) = this@MainActivity.chooseVoice(id)

        override fun chooseAssistant() = startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))

        override fun answerSms(answer: SmsAnswer) =
            when (answer) {
                SmsAnswer.Send -> this@MainActivity.sendSms()
                SmsAnswer.InApp -> smsInApp()
                SmsAnswer.Cancel -> cancelSms()
            }
    }

    companion object {
        /** Command's /cosgrove question, in [Intent.EXTRA_TEXT]. */
        const val ACTION_ASK = "io.github.aimindseye.tenseven.cosgrove.action.ASK"
        private const val MAX_SHARED = 4_000
    }
}
