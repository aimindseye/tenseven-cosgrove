package io.github.aimindseye.tenseven.cosgrove.core

import io.github.aimindseye.tenseven.cosgrove.core.AppTexts

/**
 * Every line Cosgrove shows, in English, by string resource name. res/values/strings.xml repeats
 * them (AssistantTextTest keeps the two equal) and res/values-<lang>/strings.xml translates them.
 * "%1$s" is his name unless the line says otherwise.
 */
object AssistantText {
    val EN: Map<String, String> =
        mapOf(
            "greeting" to "Good day. %1\$s at your service. How may I help?",
            "message_hint" to "Ask %1\$s",
            "thinking" to "%1\$s is considering…",
            "keys_hint" to "Enter sends · Shift+Enter new line · hold Space to talk · Menu settings",
            "send" to "Send",
            "settings" to "Settings",
            "new_chat" to "New conversation",
            "done" to "Done",
            "setup_first" to "Choose where my answers come from in Settings.",
            "name" to "Name",
            "appearance" to "Appearance",
            "appearance_phone" to "Phone theme",
            "appearance_phone_detail" to "Uses your phone's colours and its light or dark setting.",
            "appearance_tenseven" to "TenSeven",
            "provider" to "Where my answers come from",
            "provider_ollama" to "Ollama on your network",
            "provider_ollama_detail" to "Free. Nothing leaves your home network.",
            "provider_custom" to "Other server on your network",
            "provider_custom_detail" to "LM Studio, llama.cpp or any server with an OpenAI-style API.",
            "provider_hosted_detail" to
                "Free plan with your own key. Your messages go to %1\$s; " +
                "free plans have limits and may use messages for training.",
            "address" to "Server address",
            "address_hint" to "For example 192.168.1.20",
            "ollama_address_detail" to
                "Your computer's address. Ollama must listen on the network: " +
                "set OLLAMA_HOST=0.0.0.0 and restart it.",
            "api_key" to "API key",
            "api_key_hint" to "Paste the key from the provider's website",
            "model" to "Model",
            "model_none" to "No model chosen. Test the connection to list them.",
            "test_connection" to "Test connection",
            "testing" to "Connecting…",
            "models_found" to "Connected. %1\$s models found; choose one below.",
            "no_models" to "Connected, but the server lists no models.",
            "error_provider" to "Choose where my answers come from first.",
            "error_address" to "Enter your server's address, for example 192.168.1.20.",
            "error_plain_http" to "Plain http only works on your own network. Use an https address.",
            "error_key" to "Enter your API key first.",
            "error_model" to "Choose a model in Settings first.",
            "error_unreachable" to "I couldn't reach the server. Check the address and that it is running.",
            "error_timeout" to "The server took too long to answer.",
            "error_server" to "The server answered: %1\$s",
            "privacy_note" to "Conversations stay in memory only and are gone when you start a new one.",
            "talk" to "Hold to talk",
            "listening" to "Listening… let go when you're done.",
            "voice" to "Voice",
            "voice_detail" to
                "Hold Space in an empty message box, or hold Talk, and speak (English for now). " +
                "Speech becomes text on this phone and waits for you to send it. Nothing listens unless you hold.",
            "field_number" to "Number",
            "field_address" to "Address",
            "field_birthday" to "Birthday",
            "field_email" to "Email",
            "contact_line" to "%1\$s · %2\$s: %3\$s",
            "contact_work" to "%1\$s (Work)",
            "contact_missing" to "%1\$s · %2\$s: not saved",
            "contact_none" to "I couldn't find %1\$s in your contacts.",
            "last_none" to "No texts with %1\$s on this phone.",
            "last_sent" to "You last texted %1\$s on %2\$s: “%3\$s”",
            "last_received" to "%1\$s last texted you on %2\$s: “%3\$s”",
            "agenda_none" to "Nothing on your calendar %1\$s.",
            "agenda_header" to "Your calendar %1\$s:",
            "all_day" to "All day",
            "period_today" to "today",
            "period_tomorrow" to "tomorrow",
            "period_morning" to "this morning",
            "period_afternoon" to "this afternoon",
            "period_evening" to "this evening",
            "period_tomorrow_morning" to "tomorrow morning",
            "period_tomorrow_afternoon" to "tomorrow afternoon",
            "period_tomorrow_evening" to "tomorrow evening",
            "alarm_set" to "Alarm set for %1\$s.",
            "timer_set" to "Timer set for %1\$s.",
            "clock_failed" to "No clock app could do that.",
            "sms_read_permission" to "Allow reading texts so I can check.",
            "calendar_permission" to "Allow reading your calendar so I can check.",
            "contacts_permission" to "Allow contacts so I can look them up.",
            "help_text" to
                "Without a model I can still: “text Anna: running late” or “/send Anna on WhatsApp: …”, " +
                "“Anna's number”, “where does Anna live”, “when is Anna's birthday”, “when did I last text " +
                "Anna”, “how does my afternoon look”, “what's on tomorrow”, “alarm 6:30 am”, “timer 10 " +
                "minutes”.",
            "voice_languages" to "%1\$s MB · %2\$s",
            "quick_hint" to "Ask %1\$s, or type @ to text someone",
            "quick_message_hint" to "Message",
            "quick_try" to "Text “%1\$s”",
            "quick_open" to "Open %1\$s",
            "quick_remove" to "Remove recipient",
            "sms_open_in" to "Open in %1\$s",
            "sms_no_app" to "No app could open the text.",
            "messages_app" to "Messages",
            "texts" to "Texts",
            "texts_detail" to
                "Where prepared texts go. Apps other than Messages open with the text filled in, " +
                "for you to send there.",
            "send_automatically" to "Send automatically",
            "send_automatically_detail" to "Send sends the text from your SIM at once. Off: texts open in Messages.",
            "voice_download" to "Download speech model (%1\$s MB)",
            "voice_downloading" to "Downloading the speech model…",
            "voice_ready" to "Speech model ready.",
            "voice_remove" to "Remove speech model",
            "voice_missing" to "To talk, download the speech model in Settings.",
            "voice_failed" to "The speech model couldn't be downloaded.",
            "voice_permission" to "Allow the microphone so I can hear you while you hold.",
            "voice_nothing" to "I didn't catch that.",
            // Texts (SMS): only after the owner presses Send. %1$s is the contact here, %2$s the number.
            "sms_ready" to "I've prepared a text to %1\$s. Check it below and send it if it's right.",
            "sms_to" to "To %1\$s · %2\$s",
            "sms_send" to "Send text",
            "sms_sent" to "Sent to %1\$s.",
            "sms_draft" to "I couldn't send it from here, so it's waiting in Messages for you to send.",
            "sms_send_permission" to "Allow sending texts so I can send it for you.",
            "assistant" to "Phone assistant",
            "assistant_on" to "I'm your phone's assistant: the assist gesture opens my quick bar over any app.",
            "assistant_hint" to
                "Choose me as your digital assistant so the assist gesture opens my quick bar over any app.",
            "assistant_choose" to "Choose assistant",
            "sms_cancel" to "Cancel",
            "sms_cancelled" to "Not sent.",
            "sms_no_contact" to "I couldn't find %1\$s in your contacts. Try their number, or the name as it's saved.",
            "sms_contacts_permission" to "Allow contacts so I can find who to text.",
        )

    val t = AppTexts(EN)
}
