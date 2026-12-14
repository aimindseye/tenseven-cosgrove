package io.github.aimindseye.tenseven.cosgrove.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechAndPlanTest {
    @Test
    fun recognizerResultsBecomeOneLine() {
        assertEquals("good morning", Speech.textOf("""{"text" : " good morning "}"""))
        assertEquals("", Speech.textOf("""{"partial" : "go"}"""))
        assertEquals("", Speech.textOf("not json"))
        assertEquals("what time is it", Speech.join(listOf("what time", "", " is it ")))
    }

    @Test
    fun heardWordsJoinTheDraft() {
        assertEquals("hello", Speech.appendToDraft("", "hello"))
        assertEquals("note: hello", Speech.appendToDraft("note: ", "hello"))
    }

    @Test
    fun modelArchiveStaysInsideItsFolder() {
        assertEquals("am/final.mdl", Speech.entryPath("vosk-model-small-en-us-0.15/am/final.mdl"))
        assertNull(Speech.entryPath("vosk-model-small-en-us-0.15/"))
        assertNull(Speech.entryPath("vosk-model-small-en-us-0.15/../../evil"))
        assertNull(Speech.entryPath("model/./conf"))
    }

    @Test
    fun askingNeedsProviderAddressKeyAndModel() {
        val turns = listOf(ChatTurn(fromOwner = true, text = "hi"))
        assertEquals(AskPlan.Blocked("error_provider"), AskPlan.chat(AssistantSettings(), turns))
        val ollama = AssistantSettings(provider = AssistantProvider.Ollama)
        assertEquals(AskPlan.Blocked("error_address"), AskPlan.chat(ollama, turns))
        assertEquals(
            AskPlan.Blocked("error_plain_http"),
            AskPlan.chat(ollama.copy(address = "http://example.com"), turns),
        )
        assertEquals(AskPlan.Blocked("error_model"), AskPlan.chat(ollama.copy(address = "192.168.1.20"), turns))
        val groq =
            AssistantSettings(
                provider = AssistantProvider.Groq,
                address = "https://api.example.invalid/v1",
                model = "llama",
            )
        assertEquals(AskPlan.Blocked("error_key"), AskPlan.chat(groq, turns))
        val send = AskPlan.chat(ollama.copy(address = "192.168.1.20", model = "llama3.2"), turns) as AskPlan.Send
        assertEquals("http://192.168.1.20:11434/v1", send.base)
        assertTrue(send.body.contains("\"llama3.2\""))
        assertEquals(AskPlan.Send("https://api.example.invalid/v1", ""), AskPlan.target(groq.copy(apiKey = "k")))
    }

    @Test
    fun onlyTheKnownModelArchiveIsAccepted() {
        val abc =
            java.security.MessageDigest
                .getInstance("SHA-256")
                .digest("abc".toByteArray())
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Speech.hex(abc))
        SpeechModels.ALL.forEach { model ->
            assertEquals(model.id, 64, model.sha256.length)
            assertFalse(model.id, SpeechModels.accepts(model, model.bytes ?: 0L, Speech.hex(abc)))
            assertFalse(model.id, SpeechModels.accepts(model, 0L, ""))
        }
        val vosk = SpeechModels.VOSK_SMALL
        assertTrue(SpeechModels.accepts(vosk, 123L, vosk.sha256.uppercase()))
        val canary = SpeechModels.CANARY_180M
        assertTrue(SpeechModels.accepts(canary, canary.bytes!!, canary.sha256))
        assertFalse(
            "a truncated archive with the right hash is not the model",
            SpeechModels.accepts(canary, 1L, canary.sha256),
        )
    }

    @Test
    fun theCatalogueHasUniqueIdsAndAnEnglishDefault() {
        assertEquals(
            SpeechModels.ALL.size,
            SpeechModels.ALL
                .map { it.id }
                .toSet()
                .size,
        )
        assertEquals(
            SpeechModels.ALL.size,
            SpeechModels.ALL
                .map { it.folder }
                .toSet()
                .size,
        )
        assertEquals(SpeechModels.VOSK_SMALL, SpeechModels.DEFAULT)
        assertEquals(SpeechModels.DEFAULT, SpeechModels.byId("gone"))
        assertEquals(SpeechModels.CANARY_180M, SpeechModels.byId("canary-180m"))
        assertTrue(SpeechModels.ALL.all { "en" in it.languages })
    }

    @Test
    fun theModelListensInThePhonesLanguageWhenItCan() {
        assertEquals("de", SpeechModels.languageFor(SpeechModels.CANARY_180M, "de"))
        assertEquals("en", SpeechModels.languageFor(SpeechModels.CANARY_180M, "ja"))
        assertEquals("en", SpeechModels.languageFor(SpeechModels.VOSK_SMALL, "de"))
    }
}
