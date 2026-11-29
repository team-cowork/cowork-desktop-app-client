package com.cowork.desktop.client.di

import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.cowork.desktop.client.config.AppConfig
import com.cowork.desktop.client.config.GatewayService
import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.data.network.createHttpEngine
import com.cowork.desktop.client.data.network.ConnectivityMonitor
import com.cowork.desktop.client.data.remote.AuthApi
import com.cowork.desktop.client.data.remote.ChannelApi
import com.cowork.desktop.client.data.remote.ChatApi
import com.cowork.desktop.client.data.remote.PreferenceApi
import com.cowork.desktop.client.data.remote.ProjectApi
import com.cowork.desktop.client.data.remote.TeamApi
import com.cowork.desktop.client.data.remote.ThreadApi
import com.cowork.desktop.client.data.remote.UserApi
import com.cowork.desktop.client.data.remote.VoiceApi
import com.cowork.desktop.client.data.remote.MeetingNoteApi
import com.cowork.desktop.client.data.remote.WebhookApi
import com.cowork.desktop.client.data.repository.AuthRepository
import com.cowork.desktop.client.data.repository.ChannelRepository
import com.cowork.desktop.client.data.repository.ChatRepository
import com.cowork.desktop.client.data.repository.DefaultChannelRepository
import com.cowork.desktop.client.data.repository.DefaultAuthRepository
import com.cowork.desktop.client.data.repository.DefaultChatRepository
import com.cowork.desktop.client.data.repository.DefaultPreferenceRepository
import com.cowork.desktop.client.data.repository.DefaultProjectRepository
import com.cowork.desktop.client.data.repository.DefaultTeamRepository
import com.cowork.desktop.client.data.repository.DefaultThreadRepository
import com.cowork.desktop.client.data.repository.DefaultUserRepository
import com.cowork.desktop.client.data.repository.DefaultVoiceRepository
import com.cowork.desktop.client.data.repository.PreferenceRepository
import com.cowork.desktop.client.data.repository.ProjectRepository
import com.cowork.desktop.client.data.repository.TeamRepository
import com.cowork.desktop.client.data.repository.DefaultMeetingNoteRepository
import com.cowork.desktop.client.data.repository.DefaultWebhookRepository
import com.cowork.desktop.client.data.repository.MeetingNoteRepository
import com.cowork.desktop.client.data.repository.ThreadRepository
import com.cowork.desktop.client.data.repository.UserRepository
import com.cowork.desktop.client.data.repository.VoiceRepository
import com.cowork.desktop.client.data.repository.WebhookRepository
import org.koin.dsl.module

val commonModule = module {
    single { DefaultStoreFactory() }
    single { createHttpEngine() }
    single { createHttpClient(get()) }
    single<ConnectivityMonitor> { ConnectivityMonitor(httpClient = get(), healthUrl = "${AppConfig.COWORK_API_BASE_URL}/health") }
    single { AuthApi(client = get(), baseUrl = GatewayService.Authorization.baseUrl()) }
    single { TeamApi(client = get(), baseUrl = GatewayService.Team.baseUrl()) }
    single { ChannelApi(client = get(), baseUrl = GatewayService.Channel.baseUrl()) }
    single { ChatApi(client = get(), baseUrl = GatewayService.Chat.baseUrl()) }
    single { PreferenceApi(client = get(), baseUrl = GatewayService.Preference.baseUrl()) }
    single { UserApi(client = get(), baseUrl = GatewayService.User.baseUrl()) }
    single { ProjectApi(client = get(), baseUrl = GatewayService.Project.baseUrl()) }
    single { ThreadApi(client = get(), baseUrl = GatewayService.Channel.baseUrl()) }
    single { WebhookApi(client = get(), baseUrl = GatewayService.Channel.baseUrl()) }
    single { MeetingNoteApi(client = get(), baseUrl = GatewayService.Channel.baseUrl()) }
    single { VoiceApi(client = get(), baseUrl = GatewayService.Voice.baseUrl()) }
    single<AuthRepository> { DefaultAuthRepository(tokenStorage = get(), authApi = get()) }
    single<TeamRepository> { DefaultTeamRepository(authRepository = get(), teamApi = get()) }
    single<ChannelRepository> { DefaultChannelRepository(authRepository = get(), channelApi = get()) }
    single<ChatRepository> { DefaultChatRepository(authRepository = get(), chatApi = get()) }
    single<PreferenceRepository> { DefaultPreferenceRepository(authRepository = get(), preferenceApi = get()) }
    single<UserRepository> { DefaultUserRepository(authRepository = get(), userApi = get()) }
    single<ProjectRepository> { DefaultProjectRepository(authRepository = get(), projectApi = get()) }
    single<ThreadRepository> { DefaultThreadRepository(authRepository = get(), threadApi = get()) }
    single<WebhookRepository> { DefaultWebhookRepository(authRepository = get(), webhookApi = get()) }
    single<MeetingNoteRepository> { DefaultMeetingNoteRepository(authRepository = get(), meetingNoteApi = get()) }
    single<VoiceRepository> { DefaultVoiceRepository(authRepository = get(), voiceApi = get()) }
}
