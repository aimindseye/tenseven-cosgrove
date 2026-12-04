package io.github.aimindseye.tenseven.cosgrove.ui

import io.github.aimindseye.tenseven.cosgrove.core.AssistantSettings

/** What the screens ask the activity to do. */
interface AssistantActions {
    fun send(text: String)

    fun test(settings: AssistantSettings)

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

    /** The text on the confirm card: send it (as the assistant), hand it to Messages, or drop it. */
    fun answerSms(answer: SmsAnswer)
}

/** The confirm card's buttons. [Send] works only while Cosgrove is the assistant. */
enum class SmsAnswer { Send, InMessages, Cancel }
