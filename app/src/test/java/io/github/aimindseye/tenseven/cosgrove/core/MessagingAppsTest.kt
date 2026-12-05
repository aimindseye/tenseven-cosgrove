package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MessagingAppsTest {
    @Test
    fun theOwnerCanNameTheAppInATypedText() {
        assertEquals(
            ButlerAction.SendSms("Anna", "running late", "whatsapp"),
            Butler.typed("/send Anna on WhatsApp: running late"),
        )
        assertEquals(ButlerAction.SendSms("Anna Lee", "hi", "signal"), Butler.typed("text Anna Lee via signal: hi"))
        assertEquals(ButlerAction.SendSms("Mum", "home", "messages"), Butler.typed("message Mum on SMS: home"))
        // "on" followed by something that is not an app keeps the whole name.
        assertEquals(ButlerAction.SendSms("Jo on Main", "hi"), Butler.typed("text Jo on Main: hi"))
    }

    @Test
    fun theModelCanNameTheAppToo() {
        assertEquals(
            ButlerAction.SendSms("Anna", "Running late.", "telegram"),
            Butler.proposed("SEND_SMS Anna on Telegram :: Running late."),
        )
        assertTrue(Persona.system("Cosgrove").contains("on <app>"))
    }

    @Test
    fun onlyMessagesWithSendAutomaticallySendsFromHere() {
        val whatsApp = MessagingApps.byId("whatsapp")
        assertEquals(TextRoute.SendHere, MessagingApps.route(MessagingApps.MESSAGES, true))
        assertEquals(TextRoute.Draft, MessagingApps.route(MessagingApps.MESSAGES, false))
        assertEquals(TextRoute.Draft, MessagingApps.route(whatsApp, true))
        assertEquals(MessagingApps.MESSAGES, MessagingApps.byId("unknown"))
    }

    @Test
    fun draftLinksCarryTheNumberAndTheText() {
        assertEquals(
            "https://wa.me/14155550100?text=running%20late%20%26%20sorry",
            MessagingApps.whatsAppLink("+14155550100", " running late & sorry "),
        )
        assertEquals(
            "tg://resolve?phone=14155550100&text=hi",
            MessagingApps.telegramLink("+1 415 555 0100", "+14155550100", "hi"),
        )
        assertEquals("tg://resolve?domain=anna_lee&text=hi", MessagingApps.telegramLink("@anna_lee", null, "hi"))
        assertNull(MessagingApps.telegramLink("Anna Lee", null, "hi"))
        assertEquals("https://line.me/R/share?text=hi%20there", MessagingApps.lineLink("hi there"))
    }

    @Test
    fun appsAreKnownByIdAndOnlyRecipientLinksCarryTheRecipient() {
        assertEquals(
            MessagingApps.ALL.size,
            MessagingApps.ALL
                .map { it.id }
                .toSet()
                .size,
        )
        assertTrue(MessagingApps.byId("signal").carriesRecipient)
        assertFalse(MessagingApps.byId("slack").carriesRecipient)
        assertEquals("whatsapp_business", MessagingApps.named("WhatsApp Business")?.id)
    }

    @Test
    fun aSpokenTextGivesEveryReadingLongestNameFirst() {
        val readings = Butler.spoken("text Anna Lee on WhatsApp running late")
        assertEquals(
            ButlerAction.SendSms("Anna Lee", "running late", "whatsapp"),
            readings.first { it.to == "Anna Lee" },
        )
        assertEquals(ButlerAction.SendSms("Anna", "Lee on WhatsApp running late"), readings.last())
        assertEquals(
            ButlerAction.SendSms("Mum", "I'm on my way"),
            Butler.spoken("send a message to Mum saying I'm on my way").last(),
        )
        assertTrue(Butler.spoken("what is the weather").isEmpty())
        assertTrue(Butler.spoken("text Anna").isEmpty())
    }

    /** Android hides apps from Cosgrove unless the manifest's queries name them. */
    @Test
    fun theManifestQueriesEveryApp() {
        val manifest =
            listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml")
                .map(::File)
                .first { it.isFile }
        val text = manifest.readText()
        MessagingApps.PACKAGES.forEach { pkg ->
            assertTrue("queries must list $pkg", text.contains("<package android:name=\"$pkg\" />"))
        }
    }
}
