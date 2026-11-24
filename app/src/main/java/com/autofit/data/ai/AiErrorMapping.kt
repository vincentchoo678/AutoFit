package com.autofit.data.ai

import com.autofit.domain.model.AiFailureReason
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

fun mapHttpError(code: Int, body: String?): AiFailureReason = TODO("api-proxy")

fun mapHttpStatus(code: Int): AiFailureReason = when (code) {
    429 -> AiFailureReason.RATE_LIMITED
    401, 403 -> AiFailureReason.AUTH
    in 500..599 -> AiFailureReason.SERVER // includes Anthropic's 529 "overloaded"
    else -> AiFailureReason.UNKNOWN
}
