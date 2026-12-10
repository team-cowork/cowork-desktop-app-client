package com.cowork.desktop.client.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import com.cowork.desktop.client.ui.component.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import com.cowork.desktop.client.ui.component.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.cowork.desktop.client.data.remote.OAuthConsentApi
import com.cowork.desktop.client.data.remote.OAuthConsentDecision
import com.cowork.desktop.client.data.repository.AuthRepository
import com.cowork.desktop.client.navigation.DefaultRootComponent
import com.cowork.desktop.client.navigation.RootComponent
import kotlinx.coroutines.launch

@Composable
internal fun OAuthConsentOverlay(
    root: DefaultRootComponent,
    auth: AuthRepository,
    api: OAuthConsentApi,
    onRequestOpened: () -> Unit,
) {
    var pendingId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingId) {
        if (pendingId == null) {
            pendingId = DesktopOAuthCallbackRegistry.consentRequests.receive()
            onRequestOpened()
        }
    }
    val requestId = pendingId ?: return
    val stack by root.childStack.subscribeAsState()
    val dismiss = {
        DesktopOAuthCallbackRegistry.dismissConsent(requestId)
        pendingId = null
    }

    if (stack.active.instance is RootComponent.Child.Auth) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.BottomCenter) {
            Snackbar(action = { TextButton(onClick = dismiss) { Text("닫기") } }) {
                Text("로그인하면 앱 연결 요청을 확인할 수 있습니다.")
            }
        }
    } else {
        val session = remember(requestId) { OAuthConsentSession(requestId, auth, api) }
        OAuthConsentDialog(
            session = session,
            onSignInRequired = root::requireSignInForConsent,
            onClose = dismiss,
        )
    }
}

@Composable
private fun OAuthConsentDialog(
    session: OAuthConsentSession,
    onSignInRequired: () -> Unit,
    onClose: () -> Unit,
) {
    val state by session.state.collectAsState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(session) { session.load() }
    LaunchedEffect(state) {
        if (state == ConsentState.SignInRequired) onSignInRequired()
    }
    val current = state
    val submitting = current == ConsentState.Submitting
    AlertDialog(
        onDismissRequest = { if (session.state.value != ConsentState.Submitting) onClose() },
        title = { Text("앱 연결 요청") },
        text = {
            if (current is ConsentState.Ready) {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ConsentDetail("연결할 앱", current.details.clientName)
                    ConsentDetail("연결할 계정", current.email ?: current.accountId.toString())
                    ConsentDetail("결과를 받을 호스트", current.details.redirectUriHost)
                    ConsentDetail("요청 권한", current.details.scopes.joinToString("\n", transform = ::scopeLabel))
                }
            } else {
                Text(consentMessage(current))
            }
        },
        confirmButton = {
            when (current) {
                is ConsentState.Ready -> Button(
                    onClick = { scope.launch { session.decide(OAuthConsentDecision.Approve) } },
                ) { Text("허용") }
                ConsentState.LoadFailed -> Button(
                    onClick = { scope.launch { session.load() } },
                ) { Text("다시 시도") }
                is ConsentState.BrowserFailed -> Button(
                    onClick = { scope.launch { session.retryBrowser() } },
                ) { Text("브라우저 다시 열기") }
                else -> TextButton(onClick = onClose, enabled = !submitting) { Text("닫기") }
            }
        },
        dismissButton = {
            when (current) {
                is ConsentState.Ready -> TextButton(
                    onClick = { scope.launch { session.decide(OAuthConsentDecision.Deny) } },
                ) { Text("거부") }
                ConsentState.LoadFailed, is ConsentState.BrowserFailed ->
                    TextButton(onClick = onClose) { Text("닫기") }
                else -> Unit
            }
        },
    )
}

@Composable
private fun ConsentDetail(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value)
    }
}

private fun scopeLabel(scope: String): String = when (scope) {
    "workspace:read" -> "팀/채널 보기"
    "chat:read" -> "채팅 읽기"
    "chat:write" -> "채팅 쓰기"
    else -> scope
}

private fun consentMessage(state: ConsentState): String = when (state) {
    ConsentState.Waiting, ConsentState.Loading -> "연결 요청을 불러오는 중입니다."
    ConsentState.Submitting -> "연결 결과를 처리하는 중입니다."
    ConsentState.SignInRequired -> "연결 요청을 계속하려면 다시 로그인해 주세요."
    ConsentState.Expired -> "연결 요청이 만료되었습니다. 연결하려는 앱에서 처음부터 다시 시작해 주세요."
    ConsentState.AlreadyProcessed -> "이미 처리된 연결 요청입니다. 연결하려는 앱에서 처음부터 다시 시작해 주세요."
    ConsentState.Forbidden -> "현재 계정에서 연결 요청을 처리할 수 없습니다."
    ConsentState.AccountChanged -> "연결할 계정이 바뀌었습니다. 연결하려는 앱에서 처음부터 다시 시작해 주세요."
    ConsentState.LoadFailed -> "연결 요청을 불러올 수 없습니다."
    ConsentState.SubmitFailed -> "연결 결과를 확인할 수 없습니다. 연결하려는 앱에서 처음부터 다시 시작해 주세요."
    ConsentState.InvalidRedirect -> "연결 결과 주소를 열 수 없습니다. 연결하려는 앱에서 처음부터 다시 시작해 주세요."
    is ConsentState.BrowserFailed -> "기본 브라우저를 열 수 없습니다. 브라우저를 다시 열어 주세요."
    is ConsentState.BrowserOpened -> when (state.decision) {
        OAuthConsentDecision.Approve -> "연결을 허용했습니다. 브라우저에서 결과를 확인해 주세요."
        OAuthConsentDecision.Deny -> "연결을 거부했습니다. 브라우저에서 결과를 확인해 주세요."
    }
    is ConsentState.Ready -> error("동의 상세를 별도로 표시합니다.")
}
