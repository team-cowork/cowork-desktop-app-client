package com.cowork.desktop.client.feature.auth

import com.cowork.desktop.client.data.remote.OAuthConsentApi
import com.cowork.desktop.client.data.remote.OAuthConsentDecision
import com.cowork.desktop.client.data.remote.OAuthConsentDetails
import com.cowork.desktop.client.data.repository.AuthRepository
import com.cowork.desktop.client.data.repository.SessionExpiredException
import com.cowork.desktop.client.data.repository.authorized
import com.cowork.desktop.client.util.parseJwtClaims
import io.ktor.client.plugins.ClientRequestException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.URI

internal class OAuthConsentSession(
    private val requestId: String,
    private val auth: AuthRepository,
    private val api: OAuthConsentApi,
    private val browse: suspend (URI) -> Unit = { uri ->
        withContext(Dispatchers.IO) { openSystemBrowser(uri.toASCIIString()) }
    },
) {
    private val mutableState = MutableStateFlow<ConsentState>(ConsentState.Waiting)
    val state = mutableState.asStateFlow()

    suspend fun load() {
        val previous = state.value
        if (previous != ConsentState.Waiting && previous != ConsentState.LoadFailed) return
        if (!mutableState.compareAndSet(previous, ConsentState.Loading)) return
        mutableState.value = request(onFailure = ConsentState.LoadFailed) {
            auth.authorized { token ->
                val details = api.get(token, requestId)
                val account = parseJwtClaims(token)
                check(details.requestId == requestId && account.accountId != null)
                ConsentState.Ready(details, account.accountId, account.email?.takeIf(String::isNotBlank))
            }
        }
    }

    suspend fun decide(decision: OAuthConsentDecision) {
        val ready = state.value as? ConsentState.Ready ?: return
        if (!mutableState.compareAndSet(ready, ConsentState.Submitting)) return
        mutableState.value = request(onFailure = ConsentState.SubmitFailed) {
            val redirect = auth.authorized { token ->
                if (parseJwtClaims(token).accountId != ready.accountId) throw AccountChangedException()
                api.decide(token, requestId, decision)
            }
            val uri = consentBrowserRedirect(redirect) ?: return@request ConsentState.InvalidRedirect
            openBrowser(uri, decision)
        }
    }

    suspend fun retryBrowser() {
        val pending = state.value as? ConsentState.BrowserFailed ?: return
        if (!mutableState.compareAndSet(pending, ConsentState.Submitting)) return
        mutableState.value = openBrowser(pending.uri, pending.decision)
    }

    private suspend fun openBrowser(uri: URI, decision: OAuthConsentDecision): ConsentState =
        try {
            browse(uri)
            ConsentState.BrowserOpened(decision)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            ConsentState.BrowserFailed(uri, decision)
        }

    private suspend fun request(
        onFailure: ConsentState,
        block: suspend () -> ConsentState,
    ): ConsentState = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: SessionExpiredException) {
        ConsentState.SignInRequired
    } catch (_: AccountChangedException) {
        ConsentState.AccountChanged
    } catch (e: ClientRequestException) {
        when (e.response.status) {
            HttpStatusCode.Unauthorized -> ConsentState.SignInRequired
            HttpStatusCode.Forbidden -> ConsentState.Forbidden
            HttpStatusCode.NotFound, HttpStatusCode.Gone -> ConsentState.Expired
            HttpStatusCode.Conflict -> ConsentState.AlreadyProcessed
            else -> onFailure
        }
    } catch (_: Exception) {
        onFailure
    }

    private class AccountChangedException : Exception()
}

internal sealed interface ConsentState {
    data object Waiting : ConsentState
    data object Loading : ConsentState
    data class Ready(val details: OAuthConsentDetails, val accountId: Long, val email: String?) : ConsentState
    data object Submitting : ConsentState
    data object SignInRequired : ConsentState
    data object Expired : ConsentState
    data object AlreadyProcessed : ConsentState
    data object Forbidden : ConsentState
    data object AccountChanged : ConsentState
    data object LoadFailed : ConsentState
    data object SubmitFailed : ConsentState
    data object InvalidRedirect : ConsentState
    data class BrowserFailed(val uri: URI, val decision: OAuthConsentDecision) : ConsentState
    data class BrowserOpened(val decision: OAuthConsentDecision) : ConsentState
}
