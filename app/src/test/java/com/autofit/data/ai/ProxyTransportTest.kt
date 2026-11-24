package com.autofit.data.ai

import com.autofit.data.ai.dto.CompressedWorkoutDto
import com.autofit.data.ai.dto.ExerciseSwapRequestPayload
import com.autofit.data.ai.dto.ProfileMetadataDto
import com.autofit.data.ai.dto.RoutineGenerationRequestPayload
import com.autofit.data.ai.prompt.ROUTINE_PROMPT_EXAMPLE_JSON
import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthResult
import com.autofit.domain.model.AiFailureReason
import com.autofit.domain.model.AiOutcome
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import kotlinx.coroutines.CancellationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * api-proxy spec §2/§3: where the request goes and which credential it carries. A fake interceptor stands in for the
 * network: no HTTP, no real key, no real token.
 */
class ProxyTransportTest {

    private class ScriptedHttp(responses: List<Pair<Int, String>>) : Interceptor {
        private val queue = ArrayDeque(responses)
        val requests = mutableListOf<Request>()
        val bodies = mutableListOf<String>()
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            requests += request
            bodies += Buffer().also { request.body?.writeTo(it) }.readUtf8()
            val (code, body) = queue.removeFirst()
            return Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("scripted")
                .body(body.toResponseBody("application/json".toMediaType())).build()
        }
    }

    /**
     * Records every token request so the forced refresh is visible. Answers in order: a String is a token, null is signed out,
     * an [AuthError] is that failure. Asking more often than scripted fails loudly.
     */
    private class FakeTokens(private vararg val answers: Any?) {
        val calls = mutableListOf<Boolean>()
        suspend fun get(forceRefresh: Boolean): AuthResult<String> {
            calls += forceRefresh
            check(calls.size <= answers.size) { "token asked ${calls.size} times, scripted ${answers.size}" }
            return when (val a = answers[calls.size - 1]) {
                is String -> AuthResult.Success(a)
                is AuthError -> AuthResult.Failure(a)
                else -> AuthResult.Failure(AuthError.UNKNOWN) // what FirebaseAuthRepository returns when signed out
            }
        }
    }

    private val ok = 200 to buildJsonObject {
        put("stop_reason", "end_turn")
        put("content", buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", ROUTINE_PROMPT_EXAMPLE_JSON) }) })
    }.toString()
    private val swapOk = 200 to buildJsonObject {
        put("stop_reason", "end_turn")
        put("content", buildJsonArray { add(buildJsonObject { put("type", "text"); put("text", "{\"exercise\":\"Leg Press\"}") }) })
    }.toString()

    private fun proxyError(code: Int, error: String) = code to "{\"error\":\"$error\"}"

    private val payload = RoutineGenerationRequestPayload(
        profile = ProfileMetadataDto(
            experienceLevel = "CONSISTENT", experienceDescription = "d", goal = "STRENGTH", daysPerWeek = 3,
            trainingLocation = "GYM", equipmentAccess = listOf("BARBELL")
        ),
        recentWorkouts = emptyList<CompressedWorkoutDto>(),
        allowedExercises = listOf("Barbell Back Squat", "Push-Up"),
        allowedCardio = listOf("Stationary Bike")
    )

    private fun proxyClient(http: ScriptedHttp, tokens: FakeTokens) = ClaudeAiClient(
        httpClient = OkHttpClient.Builder().addInterceptor(http).build(),
        transport = AiTransport.Proxy(baseUrl = "https://proxy.test", idToken = tokens::get),
        log = {}
    )

    private fun directClient(http: ScriptedHttp) = ClaudeAiClient(
        httpClient = OkHttpClient.Builder().addInterceptor(http).build(),
        transport = AiTransport.Direct(apiKey = "test-key"),
        log = {}
    )

    @Test fun proxyMode_postsToTheProxy_withTheBearerToken_andNoApiKey() = runBlocking {
        val http = ScriptedHttp(listOf(ok))
        val outcome = proxyClient(http, FakeTokens("id-token-1")).generateRoutine(payload)
        assertTrue(outcome is AiOutcome.Success)
        val request = http.requests.single()
        assertEquals("https://proxy.test/v1/messages", request.url.toString())
        assertEquals("Bearer id-token-1", request.header("Authorization"))
        assertNull(request.header("x-api-key"))
    }

    @Test fun proxyMode_sendsExactlyTheSameBodyAsDirectMode() = runBlocking {
        val viaProxy = ScriptedHttp(listOf(ok))
        val direct = ScriptedHttp(listOf(ok))
        proxyClient(viaProxy, FakeTokens("t")).generateRoutine(payload)
        directClient(direct).generateRoutine(payload)
        assertEquals(direct.bodies.single(), viaProxy.bodies.single())
    }

    @Test fun directMode_isUnchanged_anthropicUrl_apiKey_noBearer() = runBlocking {
        val http = ScriptedHttp(listOf(ok))
        directClient(http).generateRoutine(payload)
        val request = http.requests.single()
        assertEquals("https://api.anthropic.com/v1/messages", request.url.toString())
        assertEquals("test-key", request.header("x-api-key"))
        assertNull(request.header("Authorization"))
    }

    @Test fun swap_alsoGoesThroughTheProxy() = runBlocking {
        val http = ScriptedHttp(listOf(swapOk))
        val outcome = proxyClient(http, FakeTokens("t")).substituteExercise(ExerciseSwapRequestPayload("Squat", "Legs", listOf("Leg Press")))
        assertTrue(outcome is AiOutcome.Success)
        assertEquals("https://proxy.test/v1/messages", http.requests.single().url.toString())
    }

    @Test fun a401_refreshesTheTokenOnce_thenSucceeds() = runBlocking {
        val http = ScriptedHttp(listOf(proxyError(401, "token_invalid"), ok))
        val tokens = FakeTokens("old", "fresh")
        val outcome = proxyClient(http, tokens).generateRoutine(payload)
        assertTrue(outcome is AiOutcome.Success)
        assertEquals(listOf(false, true), tokens.calls)
        assertEquals(listOf("Bearer old", "Bearer fresh"), http.requests.map { it.header("Authorization") })
    }

    @Test fun a401AfterTheRefresh_isAuth_andThereIsNoThirdTry() = runBlocking {
        val http = ScriptedHttp(listOf(proxyError(401, "token_invalid"), proxyError(401, "token_invalid")))
        val tokens = FakeTokens("old", "fresh")
        val outcome = proxyClient(http, tokens).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.AUTH, outcome.reason)
        assertEquals(2, http.requests.size)
        assertEquals(listOf(false, true), tokens.calls)
    }

    @Test fun directMode_a401_isNotRetried() = runBlocking {
        val http = ScriptedHttp(listOf(401 to "{\"type\":\"error\",\"error\":{\"message\":\"invalid x-api-key\"}}"))
        val outcome = directClient(http).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.AUTH, outcome.reason)
        assertEquals(1, http.requests.size)
    }

    @Test fun signedOut_noToken_makesNoNetworkCall() = runBlocking {
        val http = ScriptedHttp(emptyList())
        val outcome = proxyClient(http, FakeTokens(null)).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.AUTH, outcome.reason)
        assertTrue(http.requests.isEmpty())
    }

    @Test fun noTokenOnTheRefresh_isAuth_withoutASecondCall() = runBlocking {
        val http = ScriptedHttp(listOf(proxyError(401, "token_invalid")))
        val outcome = proxyClient(http, FakeTokens("old", null)).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.AUTH, outcome.reason)
        assertEquals(1, http.requests.size)
    }

    @Test fun offlineWhileRefreshingTheToken_isNetwork_notSignInAgain() = runBlocking {
        val http = ScriptedHttp(listOf(proxyError(401, "token_invalid")))
        val outcome = proxyClient(http, FakeTokens("old", AuthError.OFFLINE)).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.NETWORK, outcome.reason)
        assertEquals(1, http.requests.size)
    }

    @Test fun offlineBeforeTheFirstCall_isNetwork_andNoCall() = runBlocking {
        val http = ScriptedHttp(emptyList())
        val outcome = proxyClient(http, FakeTokens(AuthError.OFFLINE)).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.NETWORK, outcome.reason)
        assertTrue(http.requests.isEmpty())
    }

    @Test fun anUpstream401WithoutTokenInvalid_isNotRetried() = runBlocking {
        // Anthropic's own 401 (a bad Worker secret) is passed through unchanged; a fresh user token cannot fix it.
        val http = ScriptedHttp(listOf(401 to "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\"}}"))
        val tokens = FakeTokens("t")
        val outcome = proxyClient(http, tokens).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.AUTH, outcome.reason)
        assertEquals(1, http.requests.size)
        assertEquals(listOf(false), tokens.calls)
    }

    @Test fun theRetrysOwnAnswerIsWhatCounts_notATester() = runBlocking {
        val http = ScriptedHttp(listOf(proxyError(401, "token_invalid"), proxyError(403, "not_a_tester")))
        val outcome = proxyClient(http, FakeTokens("old", "fresh")).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.NOT_A_TESTER, outcome.reason)
    }

    @Test fun theRetryFailingOnTheNetwork_isNetwork() = runBlocking {
        var calls = 0
        val http = Interceptor { chain ->
            calls++
            if (calls == 1) {
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(401).message("x")
                    .body("{\"error\":\"token_invalid\"}".toResponseBody("application/json".toMediaType())).build()
            } else {
                throw java.net.UnknownHostException("offline")
            }
        }
        val outcome = ClaudeAiClient(
            httpClient = OkHttpClient.Builder().addInterceptor(http).build(),
            transport = AiTransport.Proxy("https://proxy.test", FakeTokens("old", "fresh")::get),
            log = {}
        ).generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.NETWORK, outcome.reason)
        assertEquals(2, calls)
    }

    @Test fun cancellationWhileGettingTheToken_propagates() {
        val client = ClaudeAiClient(
            httpClient = OkHttpClient.Builder().addInterceptor(ScriptedHttp(emptyList())).build(),
            transport = AiTransport.Proxy("https://proxy.test") { throw CancellationException("screen closed") },
            log = {}
        )
        assertThrows(CancellationException::class.java) { runBlocking { client.generateRoutine(payload) } }
    }

    @Test fun notATester_isItsOwnReason() = runBlocking {
        val outcome = proxyClient(ScriptedHttp(listOf(proxyError(403, "not_a_tester"))), FakeTokens("t"))
            .generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.NOT_A_TESTER, outcome.reason)
    }

    @Test fun monthlyLimit_isItsOwnReason() = runBlocking {
        val outcome = proxyClient(ScriptedHttp(listOf(proxyError(429, "monthly_limit"))), FakeTokens("t"))
            .generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.MONTHLY_LIMIT, outcome.reason)
    }

    @Test fun requestNotAllowed_isInvalidResponse() = runBlocking {
        val outcome = proxyClient(ScriptedHttp(listOf(proxyError(400, "request_not_allowed"))), FakeTokens("t"))
            .generateRoutine(payload) as AiOutcome.Failure
        assertEquals(AiFailureReason.INVALID_RESPONSE, outcome.reason)
    }

    @Test fun mapHttpError_proxyCodesFirst_thenTheStatus() {
        assertEquals(AiFailureReason.NOT_A_TESTER, mapHttpError(403, "{\"error\":\"not_a_tester\"}"))
        assertEquals(AiFailureReason.MONTHLY_LIMIT, mapHttpError(429, "{\"error\":\"monthly_limit\"}"))
        assertEquals(AiFailureReason.INVALID_RESPONSE, mapHttpError(400, "{\"error\":\"request_not_allowed\"}"))
        assertEquals(AiFailureReason.AUTH, mapHttpError(401, "{\"error\":\"token_invalid\"}"))
        // Anthropic's own errors (object-shaped) keep the status mapping.
        assertEquals(AiFailureReason.RATE_LIMITED, mapHttpError(429, "{\"type\":\"error\",\"error\":{\"type\":\"rate_limit_error\"}}"))
        assertEquals(AiFailureReason.AUTH, mapHttpError(403, "{\"type\":\"error\",\"error\":{\"type\":\"permission_error\"}}"))
        assertEquals(AiFailureReason.SERVER, mapHttpError(529, null))
        assertEquals(AiFailureReason.UNKNOWN, mapHttpError(400, "not json"))
        // A proxy code on the wrong status is not trusted.
        assertEquals(AiFailureReason.RATE_LIMITED, mapHttpError(429, "{\"error\":\"not_a_tester\"}"))
    }

    @Test fun isProxyTokenInvalid_onlyForThe401WithTheProxyCode() {
        assertTrue(isProxyTokenInvalid(401, "{\"error\":\"token_invalid\"}"))
        assertEquals(false, isProxyTokenInvalid(401, "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\"}}"))
        assertEquals(false, isProxyTokenInvalid(403, "{\"error\":\"token_invalid\"}"))
        assertEquals(false, isProxyTokenInvalid(401, null))
    }

    // --- which transport a build uses (spec §2) ---

    private val noToken: suspend (Boolean) -> AuthResult<String> = { AuthResult.Failure(AuthError.UNKNOWN) }

    @Test fun releaseBuild_alwaysUsesTheProxy_evenIfAKeyAndTheFlagWereSet() {
        val t = selectAiTransport(isDebug = false, useDirectKey = true, apiKey = "sk-ant-x", baseUrl = "https://api.autofitmy.com", idToken = noToken)
        assertTrue(t is AiTransport.Proxy)
        assertEquals("https://api.autofitmy.com", (t as AiTransport.Proxy).baseUrl)
    }

    @Test fun debugBuild_withoutTheFlag_usesTheProxy() {
        assertTrue(selectAiTransport(isDebug = true, useDirectKey = false, apiKey = "sk-ant-x", baseUrl = "https://b", idToken = noToken) is AiTransport.Proxy)
    }

    @Test fun debugBuild_withTheFlagAndAKey_usesTheDirectKey() {
        val t = selectAiTransport(isDebug = true, useDirectKey = true, apiKey = "sk-ant-x", baseUrl = "https://b", idToken = noToken)
        assertEquals(AiTransport.Direct("sk-ant-x"), t)
    }

    @Test fun debugBuild_withTheFlagButNoKey_usesTheProxy() {
        assertTrue(selectAiTransport(isDebug = true, useDirectKey = true, apiKey = " ", baseUrl = "https://b", idToken = noToken) is AiTransport.Proxy)
    }

    @Test fun aTrailingSlashOnTheBaseUrl_doesNotDoubleTheSlash() = runBlocking {
        val http = ScriptedHttp(listOf(ok))
        ClaudeAiClient(
            httpClient = OkHttpClient.Builder().addInterceptor(http).build(),
            transport = AiTransport.Proxy(baseUrl = "https://proxy.test/", idToken = FakeTokens("t")::get),
            log = {}
        ).generateRoutine(payload)
        assertEquals("https://proxy.test/v1/messages", http.requests.single().url.toString())
    }
}
