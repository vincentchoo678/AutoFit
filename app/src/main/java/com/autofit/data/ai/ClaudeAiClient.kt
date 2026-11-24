package com.autofit.data.ai

import com.autofit.BuildConfig
import com.autofit.data.ai.dto.AiRoutineResponseDto
import com.autofit.data.ai.dto.AiSwapResponseDto
import com.autofit.data.ai.dto.ExerciseSwapRequestPayload
import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.data.ai.prompt.buildOutputConfig
import com.autofit.data.ai.prompt.buildRoutineSchema
import com.autofit.data.ai.prompt.buildRoutineSystemPrompt
import com.autofit.data.ai.prompt.buildRoutineUserMessage
import android.util.Log
import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import com.autofit.domain.model.AiUsage
import com.autofit.domain.common.AutoFitConstants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.time.Duration

/**
 * Sends the Anthropic Messages API request for the two cloud jobs only: routine generation and exercise substitution.
 * Every answer is parsed into the DTOs or failed whole.
 *
 * api-proxy spec: by default the request goes to the AutoFit proxy (backend/proxy) with the user's Firebase ID token, and the
 * proxy adds the key server-side, so release builds carry no Anthropic key. [AiTransport.Direct] is for owner testing only.
 */
class ClaudeAiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(Duration.ofSeconds(AutoFitConstants.AI_CONNECT_TIMEOUT_SECONDS))
        .writeTimeout(Duration.ofSeconds(AutoFitConstants.AI_WRITE_TIMEOUT_SECONDS))
        .readTimeout(Duration.ofSeconds(AutoFitConstants.AI_READ_TIMEOUT_SECONDS))
        .callTimeout(Duration.ofSeconds(AutoFitConstants.AI_CALL_TIMEOUT_SECONDS))
        .build(),
    private val transport: AiTransport,
    private val json: Json = Json { ignoreUnknownKeys = true },
    /**
     * Raw text for the log only (never headers or the key). Tests pass a no-op; Android's Log is not available there.
     * Release builds log nothing from the AI client (final-audit finding, security-audit re-audit row 4).
     */
    private val log: (String) -> Unit = { if (BuildConfig.DEBUG) Log.w(TAG, it) }
) : AiClient {

    private val fallbackCount = AtomicInteger(0)

    /** How many times the name enum had to be dropped because the API called the schema too complex (diagnostics). */
    val schemaFallbacks: Int get() = fallbackCount.get()

    override suspend fun generateRoutine(
        payload: RoutineGenerationRequestPayload,
        repairNote: String?
    ): AiOutcome<AiRoutineResponseDto> {
        val userMessage = buildRoutineUserMessage(payload, repairNote)
        val systemPrompt = buildRoutineSystemPrompt()
        suspend fun request(withNameEnum: Boolean) = callClaude(
            model = MODEL_ROUTINE_GENERATION,
            systemPrompt = systemPrompt,
            userMessage = userMessage,
            outputConfig = buildOutputConfig(buildRoutineSchema(payload.allowedExercises, payload.allowedCardio, withNameEnum)),
            maxTokens = AutoFitConstants.AI_MAX_TOKENS_ROUTINE,
            parse = { AiOutcome.Success(json.decodeFromString(AiRoutineResponseDto.serializer(), it)) }
        )

        val first = request(withNameEnum = true)
        // HTTP 400 "Schema is too complex": retry ONCE with a plain-string name (the name guardrail still applies).
        if (first is AiOutcome.Failure && first.message.contains("too complex", ignoreCase = true)) {
            fallbackCount.incrementAndGet()
            log("Routine schema was too complex for the API: retrying once without the exercise-name enum")
            return request(withNameEnum = false)
        }
        return first
    }

    override suspend fun substituteExercise(
        payload: ExerciseSwapRequestPayload
    ): AiOutcome<AiSwapResponseDto> {
        val userMessage = buildSwapPrompt(payload.originalExerciseName, payload.muscleGroup, payload.candidateNames)
        return callClaude(
            model = MODEL_EXERCISE_SWAP,
            systemPrompt = EXERCISE_SWAP_SYSTEM_PROMPT,
            userMessage = userMessage,
            parse = ::parseSwapResponse
        )
    }

    private suspend fun <T> callClaude(
        model: String,
        systemPrompt: String,
        userMessage: String,
        parse: (String) -> AiOutcome<T>,
        /** Structured outputs: `output_config` of the request. Null for the swap call. */
        outputConfig: JsonObject? = null,
        maxTokens: Int = AutoFitConstants.AI_MAX_TOKENS_SWAP
    ): AiOutcome<T> = withContext(Dispatchers.IO) {
        // Response time (evaluation evidence): request sent -> body read. Stays null when no HTTP response came back.
        var httpDurationMs: Long? = null
        fun timedUsage(usage: AiUsage?): AiUsage? =
            httpDurationMs?.let { d -> usage?.copy(durationMs = d) ?: AiUsage(durationMs = d) } ?: usage
        try {
            val requestBodyJson = buildJsonObject {
                put("model", model)
                put("max_tokens", maxTokens)
                // Routine generation is schema-constrained; hidden thinking used the whole token budget
                // (stop_reason=max_tokens, only a thinking block), leaving no JSON. Swap sends no such field.
                if (outputConfig != null) putJsonObject("thinking") { put("type", "disabled") }
                put("system", systemPrompt)
                if (outputConfig != null) put("output_config", outputConfig)
                putJsonArray("messages") {
                    addJsonObject {
                        put("role", "user")
                        put("content", userMessage)
                    }
                }
            }

            val bodyText = requestBodyJson.toString()
            val firstRequest = when (val built = buildRequest(bodyText, forceRefresh = false)) {
                is Built.Ready -> built.request
                is Built.NoToken -> return@withContext built.failure
            }
            var startNanos = System.nanoTime()
            val firstResponse = httpClient.newCall(firstRequest).execute()
            // Peek only at a proxy 401 (cheap, leaves the body readable); close the response if even that read fails.
            val retryWithFreshToken = transport is AiTransport.Proxy && firstResponse.code == 401 &&
                try {
                    isProxyTokenInvalid(firstResponse.code, firstResponse.peekBody(PEEK_BYTES).string())
                } catch (e: IOException) {
                    firstResponse.close()
                    throw e
                }
            val finalResponse = if (retryWithFreshToken) {
                // The ID token can expire between Firebase's own refreshes: fetch a fresh one and try ONCE more (spec §2).
                firstResponse.close()
                log("HTTP 401 token_invalid from the proxy: retrying once with a refreshed sign-in token")
                val retry = when (val built = buildRequest(bodyText, forceRefresh = true)) {
                    is Built.Ready -> built.request
                    is Built.NoToken -> return@withContext built.failure
                }
                startNanos = System.nanoTime()
                httpClient.newCall(retry).execute()
            } else {
                firstResponse
            }
            finalResponse.use { response ->
                if (!response.isSuccessful) {
                    // The API error text (e.g. "Schema is too complex") is useful and safe: no headers, no key.
                    val errorBody = response.body?.string()
                    httpDurationMs = (System.nanoTime() - startNanos) / 1_000_000
                    debugLogError(response.code, errorBody)
                    val detail = errorDetail(errorBody)
                    log("HTTP ${response.code}" + if (detail.isNotEmpty()) ": $detail" else "")
                    return@withContext AiOutcome.Failure(
                        mapHttpError(response.code, errorBody), "HTTP ${response.code}" + if (detail.isNotEmpty()) ": $detail" else "",
                        usage = timedUsage(null)
                    )
                }

                val body = response.body?.string()
                httpDurationMs = (System.nanoTime() - startNanos) / 1_000_000
                val rawBody = body
                    ?: return@withContext AiOutcome.Failure(AiFailureReason.INVALID_RESPONSE, "Empty response body", usage = timedUsage(null))

                val envelope = json.parseToJsonElement(rawBody).jsonObject
                val stopReason = envelope["stop_reason"]?.jsonPrimitive?.content
                val usage = timedUsage(parseUsage(envelope))
                debugLogSuccess(response.code, stopReason, rawBody)
                if (stopReason == "max_tokens") {
                    return@withContext AiOutcome.Failure(
                        AiFailureReason.INVALID_RESPONSE,
                        "The AI's reply was cut off because it was too long. Please try again.",
                        usage = usage
                    )
                }

                if (stopReason == "refusal") {
                    // The output of a refusal may not match the schema: never parse it.
                    return@withContext AiOutcome.Failure(AiFailureReason.INVALID_RESPONSE, "The AI declined to answer. Please try again.", usage = usage)
                }

                val textBlock = extractTextBlock(rawBody)
                    ?: return@withContext AiOutcome.Failure(
                        AiFailureReason.INVALID_RESPONSE,
                        "No text content block in Cloud AI response",
                        usage = usage
                    )

                val cleaned = stripMarkdownFences(textBlock)
                // A parse failure still cost tokens, so the usage is kept on the failure too.
                val parsed = try {
                    parse(cleaned)
                } catch (e: SerializationException) {
                    AiOutcome.Failure(AiFailureReason.INVALID_RESPONSE, "Malformed JSON from Cloud AI: ${e.message}")
                }
                when (parsed) {
                    is AiOutcome.Success -> parsed.copy(usage = usage)
                    is AiOutcome.Failure -> parsed.copy(usage = usage)
                }
            }
        } catch (e: IOException) {
            // Raw text is for the log only (no headers, no key); the UI shows a friendly message per reason.
            log("AI request failed: ${e.javaClass.simpleName}: ${e.message}")
            AiOutcome.Failure(mapAiException(e), e.javaClass.simpleName)
        } catch (e: SerializationException) {
            // Response came back but didn't match the schema — treat as
            // INVALID_RESPONSE distinct from HALLUCINATED_EXERCISE, which is
            // reserved for "well-formed JSON, unknown exercise name" (that
            // check happens one layer up, after this returns Success).
            AiOutcome.Failure(AiFailureReason.INVALID_RESPONSE, "Malformed JSON from Cloud AI: ${e.message}", usage = timedUsage(null))
        } catch (e: CancellationException) {
            throw e // a cancelled screen stays cancelled; it must not turn into an UNKNOWN failure
        } catch (e: Exception) {
            log("AI request failed: ${e.javaClass.simpleName}: ${e.message}")
            AiOutcome.Failure(AiFailureReason.UNKNOWN, e.javaClass.simpleName)
        }
    }

    /**
     * The same body for both transports; only the URL and the credential differ. Proxy mode sends the Firebase ID token and
     * never an API key. [Built.NoToken] when the proxy needs a token and there is none: the caller then makes no call.
     */
    private suspend fun buildRequest(bodyText: String, forceRefresh: Boolean): Built {
        val builder = Request.Builder()
        when (transport) {
            is AiTransport.Direct -> builder.url(ANTHROPIC_MESSAGES_URL).addHeader("x-api-key", transport.apiKey)
            is AiTransport.Proxy -> when (val token = transport.idToken(forceRefresh)) {
                is AuthResult.Success ->
                    builder.url(transport.baseUrl.trimEnd('/') + PROXY_MESSAGES_PATH).addHeader("Authorization", "Bearer ${token.value}")
                is AuthResult.Failure -> return Built.NoToken(noTokenFailure(token.error))
            }
        }
        return Built.Ready(
            builder
                .addHeader("anthropic-version", ANTHROPIC_API_VERSION)
                .addHeader("content-type", "application/json")
                .post(bodyText.toRequestBody("application/json".toMediaType()))
                .build()
        )
    }

    private sealed interface Built {
        data class Ready(val request: Request) : Built
        data class NoToken(val failure: AiOutcome.Failure) : Built
    }

    /** Offline while fetching the token is a network problem, not a sign-in problem; anything else means sign in again. */
    private fun noTokenFailure(error: AuthError): AiOutcome.Failure {
        log("No sign-in token (${error.name}): AI request not sent")
        val reason = if (error == AuthError.OFFLINE) AiFailureReason.NETWORK else AiFailureReason.AUTH
        return AiOutcome.Failure(reason, "No sign-in token: ${error.name}")
    }

    /** DEBUG-only diagnostics. Logs response data only: never the key, request headers or request body. */
    private fun debugLogError(status: Int, body: String?) {
        if (!BuildConfig.DEBUG) return
        val error = try {
            body?.let { json.parseToJsonElement(it).jsonObject["error"]?.jsonObject }
        } catch (e: Exception) {
            null
        }
        val type = error?.get("type")?.jsonPrimitive?.content
        val message = error?.get("message")?.jsonPrimitive?.content ?: body?.take(500)
        log("DEBUG http=$status error.type=$type error.message=$message")
    }

    private fun debugLogSuccess(status: Int, stopReason: String?, rawBody: String) {
        if (!BuildConfig.DEBUG) return
        val text = try {
            extractTextBlock(rawBody)?.take(500)
        } catch (e: Exception) {
            null
        }
        val usage = try {
            json.parseToJsonElement(rawBody).jsonObject.let { e ->
                "blocks=" + e["content"]?.jsonArray?.map { it.jsonObject["type"]?.jsonPrimitive?.content } +
                    " usage=" + e["usage"]
            }
        } catch (e: Exception) {
            ""
        }
        log("DEBUG http=$status stop_reason=$stopReason $usage text[0..500]=$text")
    }

    /** `usage` of a success response; missing fields count as 0. Counts only. */
    private fun parseUsage(envelope: JsonObject): AiUsage? {
        val u = envelope["usage"] as? JsonObject ?: return null
        fun n(key: String) = u[key]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
        return AiUsage(n("input_tokens"), n("output_tokens"), n("cache_read_input_tokens"), n("cache_creation_input_tokens"))
    }

    /** The `error.message` of an API error body (or its first 200 characters); empty when there is none. */
    private fun errorDetail(body: String?): String {
        if (body.isNullOrBlank()) return ""
        return try {
            json.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
                ?: body.take(200)
        } catch (e: Exception) {
            body.take(200)
        }
    }

    /** Anthropic's Messages API wraps model output in a content-blocks envelope; pull the first text block out. */
    private fun extractTextBlock(rawResponseBody: String): String? {
        val envelope = json.parseToJsonElement(rawResponseBody).jsonObject
        return envelope["content"]?.jsonArray
            ?.firstOrNull { it.jsonObject["type"]?.jsonPrimitive?.content == "text" }
            ?.jsonObject
            ?.get("text")
            ?.jsonPrimitive
            ?.content
    }

    /** Strips ```json / ``` fences in case the model wraps its JSON despite instructions not to. */
    private fun stripMarkdownFences(text: String): String {
        return text.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    companion object {
        private const val TAG = "ClaudeAiClient"
        private const val ANTHROPIC_MESSAGES_URL = "https://api.anthropic.com/v1/messages"
        /** Enough of a 401 body to read the proxy's `{"error":"token_invalid"}` without consuming it. */
        private const val PEEK_BYTES = 1024L
        /** Appended to BuildConfig.AI_BASE_URL (the Cloudflare Worker, backend/proxy). */
        private const val PROXY_MESSAGES_PATH = "/v1/messages"

        // Verify against current Anthropic API docs before shipping — this
        // header value can change independently of the client library.
        private const val ANTHROPIC_API_VERSION = "2023-06-01"

        // Model tiering: a multi-day routine needs the stronger model; a swap is one choice from a given list,
        // so a cheaper, faster model is enough. The owner maintains these strings.
        private const val MODEL_ROUTINE_GENERATION = "claude-sonnet-5"
        private const val MODEL_EXERCISE_SWAP = "claude-haiku-4-5-20251001"

        private val EXERCISE_SWAP_SYSTEM_PROMPT = """
            You are AutoFit's exercise substitution engine. You only CHOOSE one exercise from a list the user message gives you. Respond with ONLY valid JSON, no markdown code fences, no prose.
        """.trimIndent()
    }
}
