package io.github.aimindseye.tenseven.cosgrove

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings
import io.github.aimindseye.tenseven.cosgrove.core.AssistantText.t
import io.github.aimindseye.tenseven.cosgrove.core.Butler
import io.github.aimindseye.tenseven.cosgrove.core.MessagingApps
import io.github.aimindseye.tenseven.cosgrove.core.Persona
import io.github.aimindseye.tenseven.cosgrove.core.TextRoute
import io.github.aimindseye.tenseven.cosgrove.platform.AssistantStore
import io.github.aimindseye.tenseven.cosgrove.platform.MessagingHandoff
import io.github.aimindseye.tenseven.cosgrove.platform.PhoneActions
import io.github.aimindseye.tenseven.cosgrove.platform.Recipient
import io.github.aimindseye.tenseven.cosgrove.platform.SmsResult
import io.github.aimindseye.tenseven.cosgrove.ui.QuickActions
import io.github.aimindseye.tenseven.cosgrove.ui.QuickBar
import io.github.aimindseye.tenseven.cosgrove.ui.QuickState
import io.github.aimindseye.tenseven.cosgrove.ui.design.CosgroveTheme

/**
 * What the assist gesture opens: a bar over the current app. A question opens Cosgrove's chat with it; "@name"
 * picks a contact and the text goes to the chosen messaging app (or, with Messages while Cosgrove is the assistant,
 * is sent from here) only when the owner presses Send. The screen behind is never read.
 */
class QuickActivity : ComponentActivity() {
    private val store by lazy { AssistantStore(this) }
    private val phone by lazy { PhoneActions(this) }
    private val handoff by lazy { MessagingHandoff(this) }
    private val state = QuickState()
    private var settings = AssistantSettings()
    private var askedContacts = false

    private val askContacts =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) refreshSuggestions()
        }

    private val askSendSms =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) submit() else toast(t("sms_send_permission"))
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        settings = store.load()
        val name = Persona.cleanName(settings.name)
        val actions = Actions()
        setContent {
            CosgroveTheme(window = window, appearance = settings.appearance) {
                QuickBar(state, name, actions)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val app = MessagingApps.byId(settings.messagingApp)
        state.app = app
        state.route = MessagingApps.route(app, settings.sendAutomatically)
    }

    private fun type(text: String) {
        state.text = text.take(MAX_TEXT)
        refreshSuggestions()
    }

    private fun refreshSuggestions() {
        val query = state.query
        state.suggestions =
            when {
                query.isNullOrEmpty() -> {
                    emptyList()
                }

                Butler.isNumber(query) || phone.canReadContacts() -> {
                    phone.recipients(query)
                }

                else -> {
                    if (!askedContacts) {
                        askedContacts = true
                        askContacts.launch(Manifest.permission.READ_CONTACTS)
                    }
                    emptyList()
                }
            }
    }

    private fun pick(recipient: Recipient) {
        state.recipient = recipient
        state.text = ""
        state.suggestions = emptyList()
    }

    /** Enter or Send: text the picked recipient, pick the only match, or ask Cosgrove. */
    private fun submit() {
        val recipient = state.recipient
        val body = state.text.trim()
        when {
            recipient != null && body.isNotEmpty() -> text(recipient, body)
            state.query != null -> state.suggestions.singleOrNull()?.let(::pick)
            else -> ask(body)
        }
    }

    private fun text(
        recipient: Recipient,
        body: String,
    ) {
        val app = MessagingApps.byId(settings.messagingApp)
        state.route = MessagingApps.route(app, settings.sendAutomatically)
        if (state.route == TextRoute.SendHere && !phone.canSendSms()) {
            askSendSms.launch(Manifest.permission.SEND_SMS)
            return
        }
        if (state.route == TextRoute.SendHere) {
            when (phone.sendSms(recipient.number, body)) {
                SmsResult.Sent -> {
                    toast(t("sms_sent", recipient.name))
                }

                SmsResult.NoSim, SmsResult.NotAllowed, SmsResult.Failed -> {
                    phone.draftInMessages(recipient.number, body)
                    toast(t("sms_draft"))
                }
            }
        } else if (!handoff.open(MessagingApps.byId(settings.messagingApp), recipient.number, body)) {
            toast(t("sms_no_app"))
            return
        }
        finish()
    }

    /** Opens the chat; a typed question is asked there at once. */
    private fun ask(question: String) {
        val open = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (question.isNotEmpty()) open.setAction(MainActivity.ACTION_ASK).putExtra(Intent.EXTRA_TEXT, question)
        startActivity(open)
        finish()
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    private inner class Actions : QuickActions {
        override fun type(text: String) = this@QuickActivity.type(text)

        override fun pick(recipient: Recipient) = this@QuickActivity.pick(recipient)

        override fun clearRecipient() {
            state.recipient = null
        }

        override fun submit() = this@QuickActivity.submit()

        override fun openCosgrove() = ask("")

        override fun dismiss() = finish()
    }

    private companion object {
        const val MAX_TEXT = 2000
    }
}
