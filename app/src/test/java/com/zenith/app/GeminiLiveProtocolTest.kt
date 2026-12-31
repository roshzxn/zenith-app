package com.zenith.app

import com.zenith.app.data.ai.live.GEMINI_LIVE_DEFAULT_MODEL
import com.zenith.app.data.ai.live.GeminiLiveClient
import com.zenith.app.data.ai.live.GeminiLiveProtocol
import com.zenith.app.data.ai.live.LiveServerEvent
import com.zenith.app.data.ai.live.LiveToolResponse
import com.zenith.app.data.ai.live.ZenithLiveToolRegistry
import io.ktor.websocket.CloseReason
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GeminiLiveProtocolTest {

    @Test
    fun buildSetupMessage_containsExpectedLiveConfigAndTools() {
        val tools = ZenithLiveToolRegistry.buildToolDeclarations(isFamilyModeActive = true)
        val raw = GeminiLiveProtocol.buildSetupMessage(
            model = GEMINI_LIVE_DEFAULT_MODEL,
            voiceName = "Kore",
            systemInstruction = "Reply in clean English.",
            toolDeclarations = tools,
            resumeHandle = "handle_abc"
        )
        val setup = JSONObject(raw).getJSONObject("setup")
        assertEquals("models/gemini-live-1", setup.getString("model"))
        val genCfg = setup.getJSONObject("generationConfig")
        assertEquals("AUDIO", genCfg.getJSONArray("responseModalities").getString(0))
        assertEquals(
            "Kore",
            genCfg.getJSONObject("speechConfig")
                .getJSONObject("voiceConfig")
                .getJSONObject("prebuiltVoiceConfig")
                .getString("voiceName")
        )
        assertTrue(setup.has("inputAudioTranscription"))
        assertTrue(setup.has("outputAudioTranscription"))
        assertEquals("handle_abc", setup.getJSONObject("sessionResumption").getString("handle"))
        val fnDecls = setup.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations")
        assertTrue(fnDecls.length() >= 15)
    }

    @Test
    fun buildRealtimeAudioMessage_uses16kPcmMimeAndBase64() {
        val pcm = byteArrayOf(1, 2, 3, 4, 5, 6)
        val raw = GeminiLiveProtocol.buildRealtimeAudioMessage(pcm)
        val audio = JSONObject(raw).getJSONObject("realtimeInput").getJSONObject("audio")
        assertEquals("audio/pcm;rate=16000", audio.getString("mimeType"))
        assertArrayEquals(pcm, GeminiLiveProtocol.decodeBase64(audio.getString("data")))
    }

    @Test
    fun buildToolResponseMessage_preservesCallIdAndPayload() {
        val raw = GeminiLiveProtocol.buildToolResponseMessage(
            listOf(
                LiveToolResponse(
                    id = "call_42",
                    name = "get_financial_summary",
                    response = JSONObject().put("expense", 3450.0)
                )
            )
        )
        val fnResp = JSONObject(raw)
            .getJSONObject("toolResponse")
            .getJSONArray("functionResponses")
            .getJSONObject(0)
        assertEquals("call_42", fnResp.getString("id"))
        assertEquals("get_financial_summary", fnResp.getString("name"))
        assertEquals(3450.0, fnResp.getJSONObject("response").getDouble("expense"), 0.01)
    }

    @Test
    fun parseServerMessage_handlesAudioInterruptedTranscriptToolAndResumption() {
        val pcmSample = byteArrayOf(10, 0, 20, 0)
        val b64 = GeminiLiveProtocol.encodeBase64(pcmSample)
        val json = """
            {
              "serverContent": {
                "interrupted": true,
                "turnComplete": true,
                "modelTurn": {
                  "parts": [
                    { "inlineData": { "mimeType": "audio/pcm;rate=24000", "data": "$b64" } }
                  ]
                }
              },
              "inputTranscription": { "text": "Food spend" },
              "outputTranscription": { "text": "You spent 3450 rupees." },
              "sessionResumptionUpdate": { "newHandle": "resume_99", "resumable": true },
              "toolCall": {
                "functionCalls": [
                  { "id": "c1", "name": "get_budgets_status", "args": {} }
                ]
              }
            }
        """.trimIndent()

        val events = GeminiLiveProtocol.parseServerMessage(json)
        assertTrue(events.any { it is LiveServerEvent.Interrupted })
        assertTrue(events.any { it is LiveServerEvent.TurnComplete })
        assertTrue(events.any { it is LiveServerEvent.AudioChunk && it.pcm24kHz.contentEquals(pcmSample) })
        assertTrue(events.any { it is LiveServerEvent.InputTranscript && it.text == "Food spend" })
        assertTrue(events.any { it is LiveServerEvent.OutputTranscript && it.text == "You spent 3450 rupees." })
        assertTrue(events.any { it is LiveServerEvent.SessionResumptionUpdate && it.newHandle == "resume_99" && it.resumable })
        assertTrue(events.any { it is LiveServerEvent.ToolCalls && it.calls.first().name == "get_budgets_status" })
    }

    @Test
    fun parseServerMessage_handlesSetupCompleteGoAwayAndMalformedJson() {
        assertTrue(GeminiLiveProtocol.parseServerMessage("not valid json").isEmpty())
        val setup = GeminiLiveProtocol.parseServerMessage("""{"setupComplete":{}}""")
        assertTrue(setup.single() is LiveServerEvent.SetupComplete)
        val goAway = GeminiLiveProtocol.parseServerMessage("""{"goAway":{"timeLeft":"12.5s"}}""")
        val evt = goAway.single() as LiveServerEvent.GoAway
        assertEquals(12500L, evt.timeLeftMs)
    }

    @Test
    fun wsUrls_matchExpectedEndpoints() {
        val constrained = GeminiLiveProtocol.buildConstrainedWsUrl("auth_tokens/abc")
        assertTrue(constrained.contains("BidiGenerateContentConstrained"))
        assertTrue(constrained.contains("access_token=auth_tokens%2Fabc"))

        val direct = GeminiLiveProtocol.buildDirectKeyWsUrl("key123")
        assertTrue(direct.contains("BidiGenerateContent?key=key123&alt=ws"))
    }

    @Test
    fun clientSanitizeErrorMessage_redactsSecretsAndUrls() {
        val raw = "Failed connecting to wss://generativelanguage.googleapis.com/ws?key=AIzaFake123&access_token=tok999"
        val clean = GeminiLiveClient.sanitizeErrorMessage(raw)
        assertFalse(clean.contains("AIzaFake123"))
        assertFalse(clean.contains("tok999"))
        assertTrue(clean.contains("wss://[redacted]"))

        val keyParam = GeminiLiveClient.sanitizeErrorMessage("Error key=SECRET_ABC&apikey=SECRET_XYZ")
        assertFalse(keyParam.contains("SECRET_ABC"))
        assertFalse(keyParam.contains("SECRET_XYZ"))
        assertTrue(keyParam.contains("key=[redacted]"))
    }

    @Test
    fun clientFormatCloseError_surfacesQuotaAndSetupRejections() {
        val quota = GeminiLiveClient.formatCloseError(
            CloseReason(1011, "You exceeded your current quota, please check your plan and billing details."),
            receivedSetupComplete = false
        )
        assertTrue(quota.contains("1011"))
        assertTrue(quota.contains("quota", ignoreCase = true))

        val badSetup = GeminiLiveClient.formatCloseError(
            CloseReason(1007, ""),
            receivedSetupComplete = false
        )
        assertEquals("Live voice rejected setup (code 1007).", badSetup)

        val closedEarly = GeminiLiveClient.formatCloseError(null, receivedSetupComplete = false)
        assertEquals("Live voice closed before setup completed.", closedEarly)
    }
}
