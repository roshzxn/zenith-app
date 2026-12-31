package com.zenith.app.data.ai.live

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject

const val GEMINI_LIVE_DEFAULT_MODEL = "models/gemini-live-1"
const val GEMINI_LIVE_WS_BASE =
    "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService"

enum class LiveVoiceOption(
    val voiceName: String,
    val displayLabel: String,
    val description: String
) {
    ZEPHYR("Zephyr", "Zephyr", "Bright & friendly"),
    KORE("Kore", "Kore", "Warm & clear"),
    PUCK("Puck", "Puck", "Upbeat & lively"),
    AOEDE("Aoede", "Aoede", "Conversational"),
    CHARON("Charon", "Charon", "Calm & deep");

    companion object {
        fun fromName(raw: String?): LiveVoiceOption {
            if (raw.isNullOrBlank()) return ZEPHYR
            return entries.firstOrNull {
                it.name.equals(raw.trim(), ignoreCase = true) ||
                    it.voiceName.equals(raw.trim(), ignoreCase = true)
            } ?: ZEPHYR
        }
    }
}

enum class LiveDetectedLanguage(val badgeLabel: String) {
    AUTO("Auto"),
    ENGLISH("EN"),
    TAMIL("Tamil")
}

sealed interface LiveSessionState {
    data object Idle : LiveSessionState
    data object Connecting : LiveSessionState
    data object Listening : LiveSessionState
    data object Thinking : LiveSessionState
    data class ToolCalling(val label: String) : LiveSessionState
    data object Speaking : LiveSessionState
    data object Muted : LiveSessionState
    data object Reconnecting : LiveSessionState
    data class Closing(val farewellText: String, val closeApp: Boolean = false) : LiveSessionState
    data class Error(val message: String, val recoverable: Boolean = true) : LiveSessionState
}

data class LiveToolCall(
    val id: String,
    val name: String,
    val args: JSONObject
)

data class LiveToolResponse(
    val id: String,
    val name: String,
    val response: JSONObject
)

sealed interface LiveServerEvent {
    data object SetupComplete : LiveServerEvent
    data class AudioChunk(val pcm24kHz: ByteArray) : LiveServerEvent
    data class InputTranscript(val text: String) : LiveServerEvent
    data class OutputTranscript(val text: String) : LiveServerEvent
    data class ToolCalls(val calls: List<LiveToolCall>) : LiveServerEvent
    data object Interrupted : LiveServerEvent
    data object TurnComplete : LiveServerEvent
    data class SessionResumptionUpdate(val newHandle: String, val resumable: Boolean) : LiveServerEvent
    data class GoAway(val timeLeftMs: Long) : LiveServerEvent
    data class Error(val code: Int?, val message: String) : LiveServerEvent
}

data class LiveTranscriptEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis()
)

data class ChartBarItem(
    val label: String,
    val amount: Double,
    val percent: Int,
    val colorIndex: Int = 0
)

data class TransactionPreviewItem(
    val txId: Long,
    val title: String,
    val category: String,
    val paymentMethod: String,
    val dateLabel: String,
    val amount: Double,
    val isIncome: Boolean,
    val currencySymbol: String
)

data class BillPreviewItem(
    val title: String,
    val amountLabel: String,
    val dueLabel: String,
    val urgency: String, // "OVERDUE", "TODAY", "UPCOMING"
    val isAutoDebit: Boolean
)

sealed interface LiveActionCard {
    val cardId: String

    data class LoggedTransaction(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val transactionId: Long? = null,
        val serverId: String? = null,
        val title: String,
        val amount: Double,
        val typeName: String,
        val category: String,
        val paymentMethod: String,
        val currencySymbol: String,
        val isUndone: Boolean = false
    ) : LiveActionCard

    data class TransactionList(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val heading: String,
        val items: List<TransactionPreviewItem>
    ) : LiveActionCard

    data class PendingConfirmation(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val kind: PendingConfirmKind,
        val title: String,
        val subtitle: String,
        val confirmLabel: String = "Confirm",
        val payloadJson: String = "{}",
        val isResolved: Boolean = false,
        val resolutionLabel: String = ""
    ) : LiveActionCard

    data class MetricSummary(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val heading: String,
        val metrics: List<Pair<String, String>>
    ) : LiveActionCard

    data class CategoryChart(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val heading: String,
        val periodLabel: String,
        val items: List<ChartBarItem>,
        val totalAmount: Double,
        val currencySymbol: String
    ) : LiveActionCard

    data class FamilyChart(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val heading: String,
        val items: List<ChartBarItem>,
        val totalAmount: Double,
        val currencySymbol: String
    ) : LiveActionCard

    data class BudgetStatus(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val category: String,
        val spent: Double,
        val limit: Double,
        val currencySymbol: String
    ) : LiveActionCard

    data class BudgetsOverview(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val heading: String,
        val totalSpent: Double,
        val totalLimit: Double,
        val currencySymbol: String,
        val items: List<BudgetStatus>
    ) : LiveActionCard

    data class GoalStatus(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val title: String,
        val current: Double,
        val target: Double,
        val currencySymbol: String
    ) : LiveActionCard

    data class GoalsOverview(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val heading: String,
        val items: List<GoalStatus>
    ) : LiveActionCard

    data class BillsList(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val heading: String,
        val items: List<String>,
        val structuredItems: List<BillPreviewItem> = emptyList()
    ) : LiveActionCard

    data class SettingChanged(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val settingKey: String,
        val settingLabel: String,
        val oldValue: String,
        val newValue: String,
        val undoPayloadJson: String = "{}",
        val isUndone: Boolean = false
    ) : LiveActionCard

    data class QuickStatus(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val title: String,
        val subtitle: String,
        val iconKind: String = "DONE", // "SYNC", "FILTER", "WIDGET", "AI", "BILL", "DONE", "CLOSE"
        val accentKind: String = "CYAN" // "GREEN", "CYAN", "INDIGO", "AMBER", "RED"
    ) : LiveActionCard

    data class NavigationNotice(
        override val cardId: String = java.util.UUID.randomUUID().toString(),
        val label: String,
        val targetScreen: String = ""
    ) : LiveActionCard
}

enum class PendingConfirmKind {
    LOG_TRANSACTION,
    UNDO_TRANSACTION,
    DELETE_TRANSACTION,
    SET_BUDGET,
    DELETE_BUDGET,
    DELETE_GOAL,
    MARK_BILL_PAID,
    DELETE_BILL,
    SEND_FAMILY_MESSAGE
}

object GeminiLiveProtocol {

    /**
     * Encodes raw bytes to standard Base64 without line breaks.
     * Uses java.util.Base64 on JVM unit tests where android.util.Base64 may be stubbed.
     */
    internal fun encodeBase64(bytes: ByteArray): String {
        return try {
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (_: Throwable) {
            java.util.Base64.getEncoder().encodeToString(bytes)
        }
    }

    internal fun decodeBase64(value: String): ByteArray {
        return try {
            Base64.decode(value, Base64.DEFAULT)
        } catch (_: Throwable) {
            java.util.Base64.getDecoder().decode(value.replace("\n", "").replace("\r", ""))
        }
    }

    fun buildSetupMessage(
        model: String = GEMINI_LIVE_DEFAULT_MODEL,
        voiceName: String = LiveVoiceOption.ZEPHYR.voiceName,
        systemInstruction: String,
        toolDeclarations: JSONArray,
        resumeHandle: String? = null
    ): String {
        val setup = JSONObject().apply {
            put("model", if (model.startsWith("models/")) model else "models/$model")
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().put("AUDIO"))
                put("temperature", 0.6)
                put("speechConfig", JSONObject().apply {
                    put("voiceConfig", JSONObject().apply {
                        put("prebuiltVoiceConfig", JSONObject().apply {
                            put("voiceName", voiceName)
                        })
                    })
                })
            })
            put("inputAudioTranscription", JSONObject())
            put("outputAudioTranscription", JSONObject())
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().apply { put("text", systemInstruction) }))
            })
            if (toolDeclarations.length() > 0) {
                put("tools", JSONArray().put(JSONObject().apply {
                    put("functionDeclarations", toolDeclarations)
                }))
            }
            put("sessionResumption", JSONObject().apply {
                if (!resumeHandle.isNullOrBlank()) {
                    put("handle", resumeHandle)
                }
            })
        }
        return JSONObject().put("setup", setup).toString()
    }

    fun buildRealtimeAudioMessage(pcm16kHzChunk: ByteArray): String {
        return JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "audio",
                JSONObject().apply {
                    put("mimeType", "audio/pcm;rate=16000")
                    put("data", encodeBase64(pcm16kHzChunk))
                }
            )
        ).toString()
    }

    fun buildClientTextMessage(text: String): String {
        return JSONObject().put(
            "clientContent",
            JSONObject().apply {
                put("turns", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().put(JSONObject().apply { put("text", text) }))
                }))
                put("turnComplete", true)
            }
        ).toString()
    }

    fun buildToolResponseMessage(responses: List<LiveToolResponse>): String {
        val arr = JSONArray()
        responses.forEach { res ->
            arr.put(JSONObject().apply {
                put("id", res.id)
                put("name", res.name)
                put("response", res.response)
            })
        }
        return JSONObject().put(
            "toolResponse",
            JSONObject().put("functionResponses", arr)
        ).toString()
    }

    fun parseServerMessage(rawJson: String): List<LiveServerEvent> {
        val events = mutableListOf<LiveServerEvent>()
        val root = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            return events
        }

        root.optJSONObject("error")?.let { err ->
            events.add(
                LiveServerEvent.Error(
                    code = if (err.has("code")) err.optInt("code") else null,
                    message = err.optString("message", "Live voice error")
                )
            )
            return events
        }

        if (root.has("setupComplete")) {
            events.add(LiveServerEvent.SetupComplete)
        }

        root.optJSONObject("sessionResumptionUpdate")?.let { upd ->
            val handle = upd.optString("newHandle", "").ifBlank { upd.optString("new_handle", "") }
            if (handle.isNotBlank()) {
                events.add(
                    LiveServerEvent.SessionResumptionUpdate(
                        newHandle = handle,
                        resumable = upd.optBoolean("resumable", true)
                    )
                )
            }
        }

        root.optJSONObject("goAway")?.let { goAway ->
            val timeLeftStr = goAway.optString("timeLeft", "0s")
            val seconds = timeLeftStr.removeSuffix("s").toDoubleOrNull() ?: 0.0
            events.add(LiveServerEvent.GoAway((seconds * 1000).toLong().coerceAtLeast(0L)))
        }

        root.optJSONObject("toolCall")?.let { toolCall ->
            val fnCalls = toolCall.optJSONArray("functionCalls")
            if (fnCalls != null && fnCalls.length() > 0) {
                val parsedCalls = mutableListOf<LiveToolCall>()
                for (i in 0 until fnCalls.length()) {
                    val callObj = fnCalls.optJSONObject(i) ?: continue
                    val id = callObj.optString("id", "call_$i")
                    val name = callObj.optString("name", "")
                    if (name.isBlank()) continue
                    val args = callObj.optJSONObject("args") ?: JSONObject()
                    parsedCalls.add(LiveToolCall(id = id, name = name, args = args))
                }
                if (parsedCalls.isNotEmpty()) {
                    events.add(LiveServerEvent.ToolCalls(parsedCalls))
                }
            }
        }

        // Top-level transcription fields (newer Live API schema)
        root.optJSONObject("inputTranscription")?.optString("text", "")?.takeIf { it.isNotEmpty() }?.let {
            events.add(LiveServerEvent.InputTranscript(it))
        }
        root.optJSONObject("outputTranscription")?.optString("text", "")?.takeIf { it.isNotEmpty() }?.let {
            events.add(LiveServerEvent.OutputTranscript(it))
        }

        root.optJSONObject("serverContent")?.let { sc ->
            if (sc.optBoolean("interrupted", false)) {
                events.add(LiveServerEvent.Interrupted)
            }

            // Nested transcription fields (compat with v1beta variations)
            sc.optJSONObject("inputTranscription")?.optString("text", "")?.takeIf { it.isNotEmpty() }?.let {
                events.add(LiveServerEvent.InputTranscript(it))
            }
            sc.optJSONObject("outputTranscription")?.optString("text", "")?.takeIf { it.isNotEmpty() }?.let {
                events.add(LiveServerEvent.OutputTranscript(it))
            }

            sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    val inlineData = part.optJSONObject("inlineData")
                    if (inlineData != null) {
                        val mime = inlineData.optString("mimeType", "")
                        val data = inlineData.optString("data", "")
                        if (data.isNotBlank() && mime.startsWith("audio/pcm", ignoreCase = true)) {
                            runCatching { decodeBase64(data) }.getOrNull()?.let { pcm ->
                                if (pcm.isNotEmpty()) events.add(LiveServerEvent.AudioChunk(pcm))
                            }
                        }
                    }
                }
            }

            if (sc.optBoolean("turnComplete", false)) {
                events.add(LiveServerEvent.TurnComplete)
            }
        }

        return events
    }

    fun buildConstrainedWsUrl(ephemeralToken: String): String {
        val encoded = java.net.URLEncoder.encode(ephemeralToken, "UTF-8")
        return "$GEMINI_LIVE_WS_BASE.BidiGenerateContentConstrained?access_token=$encoded"
    }

    fun buildDirectKeyWsUrl(apiKey: String): String {
        val encoded = java.net.URLEncoder.encode(apiKey, "UTF-8")
        return "$GEMINI_LIVE_WS_BASE.BidiGenerateContent?key=$encoded&alt=ws"
    }
}
