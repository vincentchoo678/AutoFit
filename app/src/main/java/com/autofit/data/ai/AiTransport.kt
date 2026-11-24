package com.autofit.data.ai

/** Where an AI request goes (api-proxy spec §2). Chosen once in AutoFitApplication from BuildConfig. */
sealed interface AiTransport {
    /** Owner testing only: debug build with USE_DIRECT_KEY=true. Never used by a release build. */
    data class Direct(val apiKey: String) : AiTransport

    /** The Cloudflare Worker. [idToken] returns the Firebase ID token, or null when signed out. */
    class Proxy(val baseUrl: String, val idToken: suspend (forceRefresh: Boolean) -> String?) : AiTransport
}

fun selectAiTransport(
    isDebug: Boolean,
    useDirectKey: Boolean,
    apiKey: String,
    baseUrl: String,
    idToken: suspend (forceRefresh: Boolean) -> String?
): AiTransport = TODO("api-proxy")
