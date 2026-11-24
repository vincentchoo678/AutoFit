package com.autofit.data.ai

import com.autofit.domain.auth.AuthResult

/** Where an AI request goes (api-proxy spec §2). Chosen once in AutoFitApplication from BuildConfig. */
sealed interface AiTransport {
    /** Owner testing only: debug build with USE_DIRECT_KEY=true. Never used by a release build. */
    data class Direct(val apiKey: String) : AiTransport

    /**
     * The Cloudflare Worker. [idToken] is AuthRepository.idToken: the Firebase ID token, or why there is none (signed out,
     * offline), so an offline refresh is reported as offline rather than as "sign in again".
     */
    class Proxy(val baseUrl: String, val idToken: suspend (forceRefresh: Boolean) -> AuthResult<String>) : AiTransport
}

fun selectAiTransport(
    isDebug: Boolean,
    useDirectKey: Boolean,
    apiKey: String,
    baseUrl: String,
    idToken: suspend (forceRefresh: Boolean) -> AuthResult<String>
): AiTransport =
    // Release builds always use the proxy, even if a key were compiled in by mistake: the key must never be used from an APK
    // that leaves the owner's hands.
    if (isDebug && useDirectKey && apiKey.isNotBlank()) AiTransport.Direct(apiKey) else AiTransport.Proxy(baseUrl, idToken)
