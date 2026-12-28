package com.example.data.ai

import android.util.Log
import com.example.model.AiInsightResult
import com.example.model.ChatMessage
import com.example.model.PlantProfile
import com.example.model.SensorTelemetry
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONException
import org.json.JSONObject
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

private const val TAG = "FirebaseAiAgronomy"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val NON_RETRYABLE_PHRASES = listOf(
    "app check",
    "appcheck",
    "unauthenticated",
    "unauthorized",
    "permission denied",
    "permission_denied",
    "invalid api key",
    "api_key_invalid",
    "invalid argument",
    "invalid_argument",
)
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
    "connection reset",
    "software caused connection abort",
    "stream",
    "unexpected end",
)

interface AiAgronomyRepository {
    suspend fun analyzeIrrigationPlan(
        telemetry: SensorTelemetry,
        plant: PlantProfile,
        deepThinking: Boolean
    ): Result<AiInsightResult>

    fun streamChatReply(
        history: List<ChatMessage>,
        userMessage: String,
        telemetry: SensorTelemetry,
        plant: PlantProfile,
        deepThinking: Boolean
    ): Flow<String>
}

class UnavailableAiAgronomyRepository(
    private val reason: String = "AquaBot Gemini AI requires app/google-services.json in this build. Add GOOGLE_SERVICES_JSON in GitHub Actions Secrets and rebuild to enable live AI."
) : AiAgronomyRepository {
    override suspend fun analyzeIrrigationPlan(
        telemetry: SensorTelemetry,
        plant: PlantProfile,
        deepThinking: Boolean
    ): Result<AiInsightResult> = Result.failure(IllegalStateException(reason))

    override fun streamChatReply(
        history: List<ChatMessage>,
        userMessage: String,
        telemetry: SensorTelemetry,
        plant: PlantProfile,
        deepThinking: Boolean
    ): Flow<String> = flow {
        throw IllegalStateException(reason)
    }
}

class FirebaseAiAgronomyRepository : AiAgronomyRepository {

    private val insightSchema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "Short 4-8 word actionable irrigation status headline"),
            "recommendation" to Schema.string(description = "Concise 2-3 sentence agronomy recommendation based on telemetry and plant profile"),
            "irrigationWindow" to Schema.string(description = "Best time window or next check interval")
        )
    )

    private val systemPromptText = """
        You are AquaBot, the expert agronomy and IoT hardware advisor for AQUA ROOT INNOVATOR (NodeMCU ESP8266 smart drip irrigation kit with Capacitive Soil Moisture Sensor v1.2, Ultrasonic Tank Sensor, DHT22 temp/humidity, 5V submersible pump, Dual 18650 / 5V Adapter power, setup AP "AquaRoot-Setup" at 192.168.4.1, and Firebase paths /sensors/moisture, /sensors/temp, /sensors/humidity, /sensors/tank, /control/pump, /control/autoMode, /control/threshold).
        Give practical, accurate, concise guidance grounded in the user's live sensor telemetry.
    """.trimIndent()

    private fun buildInsightModel(
        modelName: String,
        level: ThinkingLevel,
        outputTokens: Int = 4096
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemPromptText) },
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = insightSchema
                maxOutputTokens = outputTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun buildChatModel(
        modelName: String,
        level: ThinkingLevel
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemPromptText) },
            generationConfig = generationConfig {
                // Do not set maxOutputTokens on High Thinking chat queries
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryInsightLow by lazy {
        buildInsightModel("gemini-4-hydrogen", ThinkingLevel.LOW, outputTokens = 4096)
    }
    private val primaryInsightHigh by lazy {
        // HIGH thinking tokens share maxOutputTokens with the JSON response
        buildInsightModel("gemini-4-hydrogen", ThinkingLevel.HIGH, outputTokens = 8192)
    }
    private val fallbackInsightModel by lazy {
        buildInsightModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, outputTokens = 4096)
    }

    private val primaryChatLow by lazy {
        buildChatModel("gemini-4-hydrogen", ThinkingLevel.LOW)
    }
    private val primaryChatHigh by lazy {
        buildChatModel("gemini-4-hydrogen", ThinkingLevel.HIGH)
    }
    private val fallbackChatModel by lazy {
        buildChatModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
    }

    private fun causeChain(error: Throwable): List<Throwable> =
        generateSequence(error) { it.cause }.take(6).toList()

    private fun isNonRetryableError(error: Throwable): Boolean =
        causeChain(error).any { throwable ->
            val message = throwable.message.orEmpty().lowercase()
            NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                NON_RETRYABLE_PHRASES.any { phrase -> phrase in message }
        }

    private fun isTransientStreamOrNetworkError(error: Throwable): Boolean =
        causeChain(error).any { throwable ->
            throwable is IOException ||
                throwable is SocketTimeoutException ||
                throwable is ConnectException ||
                throwable is EOFException ||
                throwable is UnknownHostException ||
                throwable is SSLException ||
                throwable.javaClass.name.contains("Serialization", ignoreCase = true)
        }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (isNonRetryableError(e)) {
            return false
        }
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        if (e is UnknownException) {
            val combinedMessage = causeChain(e).joinToString(" ") { it.message.orEmpty() }.lowercase()
            return isTransientStreamOrNetworkError(e) ||
                TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMessage) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in combinedMessage }
        }
        return false
    }

    private fun formatErrorSummary(error: Throwable): String {
        val chain = causeChain(error)
        val root = chain.lastOrNull() ?: error
        val combined = chain.joinToString(" | ") { "${it.javaClass.simpleName}: ${it.message.orEmpty()}" }
        val lower = combined.lowercase()
        return when {
            "app check" in lower || "appcheck" in lower || "403" in lower ->
                "Gemini authorization/App Check failed. Verify your connection and Firebase setup."
            root is UnknownHostException ->
                "No internet connection while contacting Gemini. Please check your network."
            root is SocketTimeoutException || error is RequestTimeoutException ->
                "Gemini connection timed out. Please try again."
            root is SSLException ->
                "Secure connection to Gemini failed. Check your network or device clock."
            root is IOException ->
                "Network error while streaming from Gemini. Please try again."
            error is UnknownException -> {
                val detail = root.message?.takeIf { it.isNotBlank() && it != "Something unexpected happened." }
                    ?: root.javaClass.simpleName
                "Gemini stream interrupted ($detail). Please tap Refresh to retry."
            }
            else -> error.localizedMessage?.takeIf { it.isNotBlank() } ?: "Gemini request failed. Please try again."
        }
    }

    private fun logFailure(action: String, error: Throwable, deepThinking: Boolean) {
        val chainDesc = causeChain(error).joinToString(" -> ") {
            "${it.javaClass.simpleName}(${it.message.orEmpty()})"
        }
        Log.e(TAG, "$action [deepThinking=$deepThinking]: $chainDesc", error)
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, Boolean) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, false) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(
                TAG,
                "Primary model hit transient error (${e.javaClass.simpleName}, cause=${e.cause?.javaClass?.simpleName}); falling back",
                e
            )
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, true) }
    }

    override suspend fun analyzeIrrigationPlan(
        telemetry: SensorTelemetry,
        plant: PlantProfile,
        deepThinking: Boolean
    ): Result<AiInsightResult> {
        val prompt = """
            Analyze this live AQUA ROOT INNOVATOR telemetry and return an irrigation plan JSON:
            - Plant Profile: ${plant.name} (Ideal soil moisture ${plant.minMoisture}%-${plant.maxMoisture}%, Ideal temp ${plant.idealTempRange})
            - Current Soil Moisture: ${telemetry.moisture}% (Status: ${telemetry.moistureStatus.label})
            - Water Tank Level: ${telemetry.tankLevel}%
            - Temperature: ${telemetry.temperatureC}°C, Humidity: ${telemetry.humidity}%
            - Pump State: ${if (telemetry.isPumpOn) "RUNNING" else "OFF"}, Auto Mode: ${telemetry.autoMode} (${telemetry.minThreshold}%-${telemetry.maxThreshold}%)
            - Power Source: ${telemetry.powerSource.label}
        """.trimIndent()

        return try {
            val primary = if (deepThinking) primaryInsightHigh else primaryInsightLow
            val jsonString = runWithFallback(primary, fallbackInsightModel) { model, isFallback ->
                try {
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                        }
                    }
                    buffer.toString()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: UnknownException) {
                    // On fallback, retry once with unary generateContent to bypass stream parser glitches
                    // or surface the concrete backend error instead of a masked UnknownException.
                    if (isFallback && !isNonRetryableError(e)) {
                        Log.w(
                            TAG,
                            "Fallback stream threw UnknownException (cause=${e.cause?.javaClass?.simpleName}); retrying unary generateContent",
                            e
                        )
                        model.generateContent(prompt).text.orEmpty()
                    } else {
                        throw e
                    }
                }
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("Gemini returned an empty response."))
            }

            val json = JSONObject(jsonString)
            Result.success(
                AiInsightResult(
                    headline = json.optString("headline", "Irrigation Analysis Ready"),
                    recommendation = json.optString("recommendation", ""),
                    irrigationWindow = json.optString("irrigationWindow", "Check again in 4 hours"),
                    isDeepThinking = deepThinking,
                    isSampleResponse = false
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI insight timed out after fallback", e)
            Result.failure(Exception("Gemini request timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: JSONException) {
            logFailure("Failed to parse Gemini irrigation plan JSON", e, deepThinking)
            Result.failure(Exception("Gemini returned incomplete JSON. Please tap Refresh to retry."))
        } catch (e: Exception) {
            logFailure("Failed to generate Gemini irrigation plan", e, deepThinking)
            Result.failure(Exception(formatErrorSummary(e), e))
        }
    }

    override fun streamChatReply(
        history: List<ChatMessage>,
        userMessage: String,
        telemetry: SensorTelemetry,
        plant: PlantProfile,
        deepThinking: Boolean
    ): Flow<String> = flow {
        val sdkHistory: List<Content> = history
            .filter { it.id != "welcome" && it.text.isNotBlank() }
            .map { msg ->
                content(if (msg.isUser) "user" else "model") {
                    text(msg.text)
                }
            }

        val enrichedPrompt = """
            [Live Context: Plant=${plant.name}, Moisture=${telemetry.moisture}%, Tank=${telemetry.tankLevel}%, Temp=${telemetry.temperatureC}°C, Humidity=${telemetry.humidity}%, Pump=${if (telemetry.isPumpOn) "ON" else "OFF"}, Auto=${telemetry.autoMode} (${telemetry.minThreshold}-${telemetry.maxThreshold}%)]
            User Question: $userMessage
        """.trimIndent()

        val primary = if (deepThinking) primaryChatHigh else primaryChatLow
        val fullReply = try {
            runWithFallback(primary, fallbackChatModel) { model, isFallback ->
                val chat = model.startChat(history = sdkHistory)
                try {
                    val buffer = StringBuilder()
                    chat.sendMessageStream(enrichedPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            emit(buffer.toString())
                        }
                    }
                    buffer.toString()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: UnknownException) {
                    if (isFallback && !isNonRetryableError(e)) {
                        Log.w(
                            TAG,
                            "Fallback chat stream threw UnknownException (cause=${e.cause?.javaClass?.simpleName}); retrying unary sendMessage",
                            e
                        )
                        val text = chat.sendMessage(enrichedPrompt).text.orEmpty()
                        if (text.isNotBlank()) {
                            emit(text)
                        }
                        text
                    } else {
                        throw e
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logFailure("Failed to stream Gemini chat reply", e, deepThinking)
            throw Exception(formatErrorSummary(e), e)
        }

        if (fullReply.isBlank()) {
            throw IllegalStateException("Gemini returned an empty chat response.")
        }
    }
}
