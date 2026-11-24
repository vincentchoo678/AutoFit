package com.autofit.data.ai

import com.autofit.domain.model.AiFailureReason
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Pure so it can be unit-tested. The raw message may be logged but must never reach the UI. */
fun mapAiException(t: Throwable): AiFailureReason = when (t) {
    is UnknownHostException, is ConnectException, is NoRouteToHostException -> AiFailureReason.NETWORK
    is SocketTimeoutException, is InterruptedIOException -> AiFailureReason.TIMEOUT
    else -> AiFailureReason.UNKNOWN
}

/**
 * The proxy answers its own refusals as `{"error":"<code>"}` (a string); Anthropic's errors carry an object there, so they
 * fall through to [mapHttpStatus]. A proxy code only counts on the status the proxy sends it with.
 */
fun mapHttpError(code: Int, body: String?): AiFailureReason = when (code to proxyErrorCode(body)) {
    403 to "not_a_tester" -> AiFailureReason.NOT_A_TESTER
    429 to "monthly_limit" -> AiFailureReason.MONTHLY_LIMIT
    400 to "request_not_allowed" -> AiFailureReason.INVALID_RESPONSE
    else -> mapHttpStatus(code)
}

/** The proxy's own "bad or expired token" answer: the only 401 worth one token refresh (an Anthropic 401 is not). */
fun isProxyTokenInvalid(code: Int, body: String?): Boolean = code == 401 && proxyErrorCode(body) == "token_invalid"

private fun proxyErrorCode(body: String?): String? {
    if (body.isNullOrBlank()) return null
    return try {
        (Json.parseToJsonElement(body).jsonObject["error"] as? JsonPrimitive)?.takeIf { it.isString }?.content
    } catch (e: SerializationException) {
        null
    } catch (e: IllegalArgumentException) {
        null // valid JSON that is not an object
    }
}

fun mapHttpStatus(code: Int): AiFailureReason = when (code) {
    429 -> AiFailureReason.RATE_LIMITED
    401, 403 -> AiFailureReason.AUTH
    in 500..599 -> AiFailureReason.SERVER // includes Anthropic's 529 "overloaded"
    else -> AiFailureReason.UNKNOWN
}
