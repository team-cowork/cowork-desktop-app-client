package com.cowork.desktop.client.feature.auth.component

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.rx.observer
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.stateFlow
import com.cowork.desktop.client.data.repository.AuthRepository
import com.cowork.desktop.client.feature.auth.OAuthLauncher
import com.cowork.desktop.client.feature.auth.store.AuthStore
import com.cowork.desktop.client.feature.auth.store.AuthStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class DefaultAuthComponent(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    authRepository: AuthRepository,
    oAuthLauncher: OAuthLauncher,
    private val onAuthenticated: () -> Unit,
    restoreSession: Boolean = true,
) : AuthComponent, ComponentContext by componentContext {

    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())

    private val store = instanceKeeper.getStore {
        AuthStoreFactory(storeFactory, authRepository, oAuthLauncher).create()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override val state: StateFlow<AuthStore.State> = store.stateFlow(scope)

    init {
        val labels = store.labels(observer { label ->
            if (label == AuthStore.Label.Authenticated) {
                // 저장된 세션으로 시작할 때도 루트 스택이 만들어진 다음 화면을 전환한다.
                scope.launch(Dispatchers.Main) { onAuthenticated() }
            }
        })
        lifecycle.doOnDestroy {
            labels.dispose()
            scope.cancel()
        }
        if (restoreSession) store.accept(AuthStore.Intent.RestoreSession)
    }

    override fun onLoginClick() = store.accept(AuthStore.Intent.Login)
}
