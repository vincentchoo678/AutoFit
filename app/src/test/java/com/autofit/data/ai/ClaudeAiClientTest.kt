package com.autofit.data.ai

import com.autofit.data.ai.dto.CompressedWorkoutDto
import com.autofit.data.ai.dto.ExerciseSwapRequestPayload
import com.autofit.data.ai.dto.ProfileMetadataDto
import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.data.ai.prompt.ROUTINE_PROMPT_EXAMPLE_JSON
import com.autofit.data.ai.prompt.buildRoutineSystemPrompt
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The request the client sends and how it reads the answer. A fake interceptor stands in for the network: no HTTP, no key. */
class ClaudeAiClientTest {

    private class ScriptedHttp(responses: List<Pair<Int, String>>) : Interceptor {
        private val queue = ArrayDeque(responses)
        val bodies = mutableListOf<JsonObject>()
        val apiVersions = mutableListOf<String?>()
        val betaHeaders = mutableListOf<String?>()
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            val buffer = Buffer()
            request.body!!.writeTo(buffer)
            bodies += Json.parseToJsonElement(buffer.readUtf8()).jsonObject
            apiVersions += request.header("anthropic-version")
            betaHeaders += request.header("anthropic-beta")
            val (code, body) = queue.removeFirst()
            return Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("scripted")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }
    }

    private fun success(text: String = ROUTINE_PROMPT_EXAMPLE_JSON, stopReason: String = "end_turn") = 200 to buildJsonObject {
        put("stop_reason", stopReason)
        put("content", buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", text) }) })
    }.toString()

    private fun successWithUsage() = 200 to buildJsonObject {
        put("stop_reason", "end_turn")
        put("content", buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", ROUTINE_PROMPT_EXAMPLE_JSON) }) })
        put("usage", buildJsonObject { put("input_tokens", 7750); put("output_tokens", 1300); put("cache_read_input_tokens", 5) })
    }.toString()

    private fun apiError(code: Int, message: String) = code to buildJsonObject {
        put("type", "error")
        put("error", buildJsonObject { put("type", "invalid_request_error"); put("message", message) })
    }.toString()

    private val payload = RoutineGenerationRequestPayload(
        profile = ProfileMetadataDto(
            experienceLevel = "CONSISTENT", experienceDescription = "d", goal = "STRENGTH", daysPerWeek = 3,
            trainingLocation = "GYM", equipmentAccess = listOf("BARBELL")
        ),
        recentWorkouts = emptyList<CompressedWorkoutDto>(),
        allowedExercises = listOf("Barbell Back Squat", "Push-Up"),
        allowedCardio = listOf("Stationary Bike")
    )

    private fun client(http: ScriptedHttp) = ClaudeAiClient(
        httpClient = OkHttpClient.Builder().addInterceptor(http).build(), transport = AiTransport.Direct("test-key"), log = {}
    )

    private fun nameEnum(body: JsonObject): JsonArray? = body["output_config"]!!.jsonObject["format"]!!.jsonObject["schema"]!!.jsonObject["properties"]!!
        .jsonObject["days"]!!.jsonObject["items"]!!.jsonObject["properties"]!!.jsonObject["exercises"]!!.jsonObject["items"]!!
        .jsonObject["properties"]!!.jsonObject["exerciseName"]!!.jsonObject["enum"]?.jsonArray

    @Test fun usage_isParsedIntoTheOutcome_missingFieldsAreZero() = runBlocking {
        val usage = client(ScriptedHttp(listOf(successWithUsage()))).generateRoutine(payload).usage!!
        assertEquals(com.autofit.domain.model.AiUsage(7750, 1300, 5, 0), usage.copy(durationMs = null))
        assertTrue((usage.durationMs ?: -1) >= 0) // response time is measured on every HTTP response
    }

    @Test fun noUsageInTheResponse_stillCarriesTheDuration_withZeroTokens() = runBlocking {
        val usage = client(ScriptedHttp(listOf(success()))).generateRoutine(payload).usage!!
        assertEquals(0, usage.inputTokens)
        assertEquals(0, usage.outputTokens)
        assertTrue((usage.durationMs ?: -1) >= 0)
    }

    @Test fun anHttpError_carriesTheDuration() = runBlocking {
        val outcome = client(ScriptedHttp(listOf(apiError(401, "invalid x-api-key")))).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.AUTH, outcome.reason)
        assertTrue((outcome.usage?.durationMs ?: -1) >= 0)
    }

    @Test fun aNetworkException_hasNoUsage_andNoDuration() = runBlocking {
        val failing = Interceptor { throw java.io.IOException("offline") }
        val c = ClaudeAiClient(httpClient = OkHttpClient.Builder().addInterceptor(failing).build(), transport = AiTransport.Direct("test-key"), log = {})
        val outcome = c.generateRoutine(payload) as AiOutcome.Failure
        assertNull(outcome.usage)
    }

    @Test fun request_carriesTheSchemaAsStructuredOutput_theNewPrompt_andNoBetaHeader() = runBlocking {
        val http = ScriptedHttp(listOf(success()))
        val outcome = client(http).generateRoutine(payload)
        assertTrue(outcome is AiOutcome.Success)
        val body = http.bodies.single()
        assertEquals("json_schema", body["output_config"]!!.jsonObject["format"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(listOf("Barbell Back Squat", "Push-Up", "Stationary Bike"), nameEnum(body)!!.map { it.jsonPrimitive.content })
        assertEquals(buildRoutineSystemPrompt(), body["system"]!!.jsonPrimitive.content)
        assertEquals("2023-06-01", http.apiVersions.single()) // unchanged
        assertNull(http.betaHeaders.single()) // no beta header for output_config
        assertTrue(body["messages"]!!.jsonArray.single().jsonObject["content"]!!.jsonPrimitive.content.contains("\"allowedCardio\""))
    }

    @Test fun answer_isParsedIntoTheDto() = runBlocking {
        val outcome = client(ScriptedHttp(listOf(success()))).generateRoutine(payload) as AiOutcome.Success
        assertEquals(3, outcome.data.days.size)
        assertEquals("CARDIO", outcome.data.days.last().exercises.last().kind)
    }

    @Test fun repairNote_isSentInTheUserMessage() = runBlocking {
        val http = ScriptedHttp(listOf(success()))
        client(http).generateRoutine(payload, repairNote = "Day count was 6, must be 4.")
        assertTrue(http.bodies.single()["messages"]!!.jsonArray.single().jsonObject["content"]!!.jsonPrimitive.content.contains("Day count was 6, must be 4."))
    }

    // ---- schema too complex: retry ONCE without the name enum ----

    @Test fun schemaTooComplex_retriesOnceWithoutTheEnum_andRecordsTheFallback() = runBlocking {
        val http = ScriptedHttp(listOf(apiError(400, "Schema is too complex for compilation."), success()))
        val client = client(http)
        val outcome = client.generateRoutine(payload)
        assertTrue(outcome is AiOutcome.Success)
        assertEquals(2, http.bodies.size)
        assertTrue(nameEnum(http.bodies[0]) != null)
        assertNull(nameEnum(http.bodies[1])) // plain string the second time
        assertEquals(1, client.schemaFallbacks)
    }

    @Test fun schemaTooComplex_twice_isOneRetryOnly() = runBlocking {
        val http = ScriptedHttp(listOf(apiError(400, "Schema is too complex for compilation."), apiError(400, "Schema is too complex for compilation.")))
        val client = client(http)
        val outcome = client.generateRoutine(payload)
        assertTrue(outcome is AiOutcome.Failure)
        assertEquals(2, http.bodies.size)
        assertEquals(1, client.schemaFallbacks)
    }

    @Test fun anyOtherBadRequest_isNotRetried() = runBlocking {
        val http = ScriptedHttp(listOf(apiError(400, "Unsupported schema keyword: minimum")))
        val client = client(http)
        val outcome = client.generateRoutine(payload) as AiOutcome.Failure
        assertEquals(1, http.bodies.size)
        assertEquals(0, client.schemaFallbacks)
        assertTrue(outcome.message.contains("HTTP 400"))
    }

    @Test fun httpFailures_mapToTheUsualReasons() = runBlocking {
        assertEquals(AiFailureReason.RATE_LIMITED, (client(ScriptedHttp(listOf(apiError(429, "slow down")))).generateRoutine(payload) as AiOutcome.Failure).reason)
        assertEquals(AiFailureReason.AUTH, (client(ScriptedHttp(listOf(apiError(401, "bad key")))).generateRoutine(payload) as AiOutcome.Failure).reason)
        assertEquals(AiFailureReason.SERVER, (client(ScriptedHttp(listOf(apiError(500, "oops")))).generateRoutine(payload) as AiOutcome.Failure).reason)
    }

    // ---- stop reasons ----

    @Test fun refusal_isInvalidResponse_andNeverParsed() = runBlocking {
        val outcome = client(ScriptedHttp(listOf(success(stopReason = "refusal")))).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.INVALID_RESPONSE, outcome.reason)
    }

    @Test fun maxTokens_isInvalidResponse() = runBlocking {
        val outcome = client(ScriptedHttp(listOf(success(stopReason = "max_tokens")))).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.INVALID_RESPONSE, outcome.reason)
    }

    @Test fun malformedJson_isInvalidResponse_neverPartiallyAccepted() = runBlocking {
        val outcome = client(ScriptedHttp(listOf(success(text = "{\"routineName\":\"x\",\"days\":[{\"dayName\":\"A\"}]}")))).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.INVALID_RESPONSE, outcome.reason)
    }

    // ---- the swap call is unchanged ----

    @Test fun swapRequest_hasNoStructuredOutput_andKeepsItsModel() = runBlocking {
        val http = ScriptedHttp(listOf(success(text = "{\"chosenExerciseName\":\"x\",\"reason\":\"y\"}")))
        client(http).substituteExercise(ExerciseSwapRequestPayload("Squat", "Legs", listOf("Leg Press")))
        val body = http.bodies.single()
        assertFalse(body.containsKey("output_config"))
        assertEquals("claude-haiku-4-5-20251001", body["model"]!!.jsonPrimitive.content)
    }

    @Test fun routineRequest_keepsTheOwnersModelString() = runBlocking {
        val http = ScriptedHttp(listOf(success()))
        client(http).generateRoutine(payload)
        assertEquals("claude-sonnet-5", http.bodies.single()["model"]!!.jsonPrimitive.content)
    }

    @Test fun apiKey_neverAppearsInTheBody() = runBlocking {
        val http = ScriptedHttp(listOf(success()))
        client(http).generateRoutine(payload)
        assertFalse(http.bodies.single().toString().contains("test-key"))
    }

    // ---- thinking used the whole token budget (the real INVALID_RESPONSE cause found on the emulator) ----

    @Test fun routineRequest_disablesThinking_andAllowsRoomForTheJson() = runBlocking {
        val http = ScriptedHttp(listOf(success()))
        client(http).generateRoutine(payload)
        val body = http.bodies.single()
        assertEquals("disabled", body["thinking"]!!.jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(8192, body["max_tokens"]!!.jsonPrimitive.content.toInt())
    }

    @Test fun swapRequest_isUnchanged_noThinkingField_and4096Tokens() = runBlocking {
        val http = ScriptedHttp(listOf(success("{\"substituteExerciseName\":\"Leg Press\"}")))
        client(http).substituteExercise(ExerciseSwapRequestPayload("Squat", "Legs", listOf("Leg Press")))
        val body = http.bodies.single()
        assertNull(body["thinking"])
        assertEquals(4096, body["max_tokens"]!!.jsonPrimitive.content.toInt())
        assertEquals("2023-06-01", http.apiVersions.single())
    }

    @Test fun thinkingOnlyReply_cutOffByMaxTokens_isInvalidResponse() = runBlocking {
        val raw = 200 to buildJsonObject {
            put("stop_reason", "max_tokens")
            put("content", buildJsonArray { add(buildJsonObject { put("type", "thinking"); put("thinking", "") }) })
        }.toString()
        val outcome = client(ScriptedHttp(listOf(raw))).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.INVALID_RESPONSE, outcome.reason)
    }
}
