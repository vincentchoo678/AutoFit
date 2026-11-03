package com.autofit.data.ai

import com.autofit.BuildConfig
import com.autofit.data.ai.dto.AiRoutineResponseDto
import com.autofit.data.ai.dto.AiSwapResponseDto
import com.autofit.data.ai.dto.ExerciseSwapRequestPayload
import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.Duration

/**
 * Direct client-side implementation calling the Anthropic Messages API.
 *
 * PREREQUISITES (per your FYP scope decision to call the API directly
 * from the Android client rather than through a backend proxy):
 *
 *   1. build.gradle (app module):
 *        buildFeatures { buildConfig = true }
 *        defaultConfig {
 *            buildConfigField("String", "CLAUDE_API_KEY", "\"${project.findProperty("CLAUDE_API_KEY") ?: ""}\"")
 *        }
 *
 *   2. local.properties (NOT committed to version control):
 *        CLAUDE_API_KEY=sk-ant-...
 *
 *   3. Dependencies:
 *        implementation("com.squareup.okhttp3:okhttp:<latest>")
 *        implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:<latest>")
 *        plugins { kotlin("plugin.serialization") }
 *
 * Known FYP-scope limitation worth stating explicitly in your report: the
 * API key ships inside the compiled APK. That's an accepted trade-off for
 * a student project (per your earlier direct-client-call decision) — a
 * production release would move this behind a backend proxy so the key
 * never leaves a server you control.
 */
class ClaudeAiClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(Duration.ofSeconds(15))
        .writeTimeout(Duration.ofSeconds(30))
        // Routine generation is a long LLM response; the 10s default cuts it off.
        .readTimeout(Duration.ofSeconds(90))
        .callTimeout(Duration.ofSeconds(120))
        .build(),
    private val apiKey: String = BuildConfig.CLAUDE_API_KEY,
    private val json: Json = Json { ignoreUnknownKeys = true }
) : AiClient {

    override suspend fun generateRoutine(
        payload: RoutineGenerationRequestPayload
    ): AiOutcome<AiRoutineResponseDto> {
        val userMessage = json.encodeToString(RoutineGenerationRequestPayload.serializer(), payload)
        return callClaude(
            model = MODEL_ROUTINE_GENERATION,
            systemPrompt = ROUTINE_GENERATION_SYSTEM_PROMPT,
            userMessage = userMessage,
            responseSerializer = AiRoutineResponseDto.serializer()
        )
    }

    override suspend fun substituteExercise(
        payload: ExerciseSwapRequestPayload
    ): AiOutcome<AiSwapResponseDto> {
        val userMessage = json.encodeToString(ExerciseSwapRequestPayload.serializer(), payload)
        return callClaude(
            model = MODEL_EXERCISE_SWAP,
            systemPrompt = EXERCISE_SWAP_SYSTEM_PROMPT,
            userMessage = userMessage,
            responseSerializer = AiSwapResponseDto.serializer()
        )
    }

    private suspend fun <T> callClaude(
        model: String,
        systemPrompt: String,
        userMessage: String,
        responseSerializer: KSerializer<T>
    ): AiOutcome<T> = withContext(Dispatchers.IO) {
        try {
            val requestBodyJson = buildJsonObject {
                put("model", model)
                put("max_tokens", MAX_TOKENS)
                put("system", systemPrompt)
                putJsonArray("messages") {
                    addJsonObject {
                        put("role", "user")
                        put("content", userMessage)
                    }
                }
            }

            val request = Request.Builder()
                .url(ANTHROPIC_MESSAGES_URL)
                .addHeader("x-api-key", apiKey)
                .addHeader("anthropic-version", ANTHROPIC_API_VERSION)
                .addHeader("content-type", "application/json")
                .post(requestBodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext AiOutcome.Failure(
                        AiFailureReason.NETWORK,
                        "Cloud AI request failed: HTTP ${response.code}"
                    )
                }

                val rawBody = response.body?.string()
                    ?: return@withContext AiOutcome.Failure(AiFailureReason.NETWORK, "Empty response body")

                val stopReason = json.parseToJsonElement(rawBody).jsonObject["stop_reason"]?.jsonPrimitive?.content
                if (stopReason == "max_tokens") {
                    return@withContext AiOutcome.Failure(
                        AiFailureReason.INVALID_RESPONSE,
                        "The AI's reply was cut off because it was too long. Please try again."
                    )
                }~

                val textBlock = extractTextBlock(rawBody)
                    ?: return@withContext AiOutcome.Failure(
                        AiFailureReason.INVALID_RESPONSE,
                        "No text content block in Cloud AI response"
                    )

                val cleaned = stripMarkdownFences(textBlock)
                val parsed = json.decodeFromString(responseSerializer, cleaned)
                AiOutcome.Success(parsed)
            }
        } catch (e: IOException) {
            AiOutcome.Failure(AiFailureReason.NETWORK, e.message ?: "Network error contacting Cloud AI")
        } catch (e: SerializationException) {
            // Response came back but didn't match the schema — treat as
            // INVALID_RESPONSE distinct from HALLUCINATED_EXERCISE, which is
            // reserved for "well-formed JSON, unknown exercise name" (that
            // check happens one layer up, after this returns Success).
            AiOutcome.Failure(AiFailureReason.INVALID_RESPONSE, "Malformed JSON from Cloud AI: ${e.message}")
        } catch (e: Exception) {
            AiOutcome.Failure(AiFailureReason.UNKNOWN, e.message ?: "Unknown Cloud AI error")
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
        private const val ANTHROPIC_MESSAGES_URL = "https://api.anthropic.com/v1/messages"

        // Verify against current Anthropic API docs before shipping — this
        // header value can change independently of the client library.
        private const val ANTHROPIC_API_VERSION = "2023-06-01"

        private const val MAX_TOKENS = 4096

        // Model tiering: routine generation involves more complex multi-day
        // reasoning, so it gets the stronger/more expensive model. Exercise
        // swap is a simple bounded lookup, so it gets a cheaper/faster one.
        // Check docs.claude.com for the current recommended model strings
        // before shipping, since these identifiers can change over time.
        private const val MODEL_ROUTINE_GENERATION = "claude-sonnet-5"
        private const val MODEL_EXERCISE_SWAP = "claude-haiku-4-5-20251001"

        private val ROUTINE_GENERATION_SYSTEM_PROMPT = """
            You are AutoFit's routine generation engine. Respond with ONLY valid JSON matching this exact schema — no markdown code fences, no prose, no explanation:

            {"routineName": string, "days": [{"dayName": string, "exercises": [{"exerciseName": string, "sets": int, "repRangeLow": int, "repRangeHigh": int, "targetRir": float}]}]}

            Rules:
            - The request includes "allowedExercises". Every exerciseName you output MUST be copied exactly, character for character, from that list. Never output a name that is not in it, and never rename, pluralise or add equipment words to a name. If you cannot fill a slot from the list, use fewer exercises rather than inventing one.
            - Use the provided profile metadata and recent workout summary to inform exercise selection, volume, and progression — do not ignore them.
            - Output raw JSON only. Any text outside the JSON object will cause a parsing failure.
        """.trimIndent()

        private val EXERCISE_SWAP_SYSTEM_PROMPT = """
            You are AutoFit's exercise substitution engine. Given an exercise name and its primary muscle group, respond with ONLY valid JSON matching this exact schema — no markdown code fences, no prose, no explanation:

            {"substituteExerciseName": string, "rationale": string}

            Rules:
            - The substitute must be a well-known, standard gym exercise name that targets the same primary muscle group and is biomechanically equivalent to the original.
            - Do not invent or rename exercises.
            - Output raw JSON only. Any text outside the JSON object will cause a parsing failure.
        """.trimIndent()
    }
}
