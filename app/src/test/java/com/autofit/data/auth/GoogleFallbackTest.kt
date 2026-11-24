package com.autofit.data.auth

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import com.autofit.domain.auth.AuthError
import com.autofit.domain.auth.AuthResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Spec §2 fallback order: authorized accounts -> any account -> the Sign in with Google button flow. */
class GoogleFallbackTest {

    private val options = listOf("authorized", "any", "button")
    private val tried = mutableListOf<String>()
    private val logs = mutableListOf<String>()

    private suspend fun attempt(behaviour: (String) -> String?) =
        firstGoogleIdToken(options, { logs += it }) { o -> tried += o; behaviour(o) }

    @Test fun firstOptionWorks() = runTest {
        assertEquals(AuthResult.Success("t1"), attempt { "t1" })
        assertEquals(listOf("authorized"), tried)
    }

    @Test fun noCredential_movesToTheNextOption() = runTest {
        val result = attempt { if (it == "button") "t3" else throw NoCredentialException() }
        assertEquals(AuthResult.Success("t3"), result)
        assertEquals(options, tried)
    }

    @Test fun allExhausted_googleUnavailable() = runTest {
        assertEquals(AuthResult.Failure(AuthError.GOOGLE_UNAVAILABLE), attempt { throw NoCredentialException() })
        assertEquals(options, tried)
        assertEquals(listOf("no credential for any option"), logs)
    }

    @Test fun cancel_stopsWithCancelled() = runTest {
        assertEquals(AuthResult.Failure(AuthError.CANCELLED), attempt { throw GetCredentialCancellationException() })
        assertEquals(listOf("authorized"), tried)
    }

    @Test fun providerConfiguration_googleUnavailable() = runTest {
        assertEquals(AuthResult.Failure(AuthError.GOOGLE_UNAVAILABLE), attempt { throw GetCredentialProviderConfigurationException() })
    }

    @Test fun otherErrors_unknown_andLoggedByClassOnly() = runTest {
        assertEquals(AuthResult.Failure(AuthError.UNKNOWN), attempt { throw GetCredentialUnknownException("secret detail") })
        assertEquals(listOf("GetCredentialUnknownException"), logs)
        logs.clear()
        assertEquals(AuthResult.Failure(AuthError.UNKNOWN), attempt { null })
        assertEquals(listOf("unexpected credential type"), logs)
    }
}
