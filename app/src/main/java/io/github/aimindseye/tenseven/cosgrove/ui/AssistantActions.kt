package io.github.aimindseye.tenseven.cosgrove.ui

import io.github.aimindseye.tenseven.cosgrove.core.AssistantProvider
import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings

/** What the screens ask the activity to do. */
interface AssistantActions {
    fun send(text: String)

    fun test(settings: AssistantSettings)

    val checkConnection: (AssistantSettings, String) -> Unit
        get() = { _, _ -> }

    val testResponse: (AssistantSettings, String) -> Unit
        get() = { _, _ -> }

    val providerSettings: (AssistantProvider) -> AssistantSettings?
        get() = { null }

    fun save(settings: AssistantSettings)

    /** Hold-to-talk: the microphone is open only from [talkDown] to [talkUp]. */
    fun talkDown()

    fun talkUp()

    fun downloadVoice()

    fun removeVoice()

    /** Chooses which speech model hold-to-talk uses (a speech model id from the catalogue). */
    fun chooseVoice(id: String)

    /** Opens the phone's setting for the default digital assistant. */
    fun chooseAssistant()

    /** The text on the confirm card: send it (as the assistant), open it in the chosen messaging app, or drop it. */
    fun answerSms(answer: SmsAnswer)
}

/** The confirm card's buttons. [Send] works only with Messages while Cosgrove is the assistant. */
enum class SmsAnswer { Send, InApp, Cancel }
