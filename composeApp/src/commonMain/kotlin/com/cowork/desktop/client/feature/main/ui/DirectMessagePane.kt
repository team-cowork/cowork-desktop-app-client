package com.cowork.desktop.client.feature.main.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cowork.desktop.client.data.remote.ChatApi
import com.cowork.desktop.client.data.repository.ChannelRepository
import com.cowork.desktop.client.data.repository.ChatRepository
import com.cowork.desktop.client.data.repository.UserRepository
import com.cowork.desktop.client.domain.model.ChatMessage
import com.cowork.desktop.client.domain.model.MessageType
import com.cowork.desktop.client.domain.model.UserProfile
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.ServerResponseException
import io.ktor.http.HttpStatusCode
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@Composable
internal fun DirectMessagePane(
    channelId: Long,
    onDismiss: () -> Unit,
    chatRepository: ChatRepository = koinInject(),
    userRepository: UserRepository = koinInject(),
    channelRepository: ChannelRepository = koinInject(),
) {
    val scope = rememberCoroutineScope()
    val windowInfo = LocalWindowInfo.current
    var messages by remember(channelId) { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var otherUser by remember(channelId) { mutableStateOf<UserProfile?>(null) }
    var showProfile by remember(channelId) { mutableStateOf(false) }
    var currentUser by remember(channelId) { mutableStateOf<UserProfile?>(null) }
    val draft = remember(channelId) { ChatDraft() }
    var canRead by remember(channelId) { mutableStateOf(false) }
    var firstPageError by remember(channelId) { mutableStateOf<String?>(null) }
    var openAttempt by remember(channelId) { mutableIntStateOf(0) }
    var isSending by remember(channelId) { mutableStateOf(false) }
    var isLoadingMore by remember(channelId) { mutableStateOf(false) }
    var hasMore by remember(channelId) { mutableStateOf(false) }
    var error by remember(channelId) { mutableStateOf<String?>(null) }

    LaunchedEffect(channelId, openAttempt) {
        firstPageError = null
        try {
            messages = fetchFirstDmPage { chatRepository.getMessages(channelId) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            firstPageError = if ((e as? ClientRequestException)?.response?.status == HttpStatusCode.Forbidden) {
                "이 대화의 메시지를 읽을 권한이 없습니다."
            } else {
                "메시지를 불러오지 못했습니다."
            }
            return@LaunchedEffect
        }
        hasMore = messages.size == ChatApi.MESSAGE_PAGE_SIZE
        canRead = true
        if (windowInfo.isWindowFocused) {
            messages.firstOrNull()?.id?.let { id ->
                runCatching { chatRepository.markChannelRead(channelId, id) }.onFailure { error = it.userMessage() }
            }
        }
    }

    LaunchedEffect(channelId, userRepository, channelRepository) {
        currentUser = userRepository.getMyProfile()
        val myId = currentUser?.id
        val peerLoaded = myId != null && runCatching {
            val peer = channelRepository.getMembers(channelId).firstOrNull { it.userId != myId }
            otherUser = peer?.let { userRepository.getUserProfile(it.userId) }
            peer == null || otherUser != null
        }.getOrDefault(false)
        // 상대 조회 실패가 헤더 기본값("다이렉트 메시지") 뒤에 묻히지 않도록 알린다.
        if (!peerLoaded) error = "대화 상대 정보를 불러오지 못했습니다."
    }

    LaunchedEffect(channelId, canRead) {
        if (!canRead) return@LaunchedEffect
        while (true) {
            delay(3_000)
            val result = runCatching { chatRepository.getMessages(channelId) }
            // DM 권한이 회수되면 이후 조회는 계속 403이므로 창을 닫아 폴링을 끝낸다.
            if ((result.exceptionOrNull() as? ClientRequestException)?.response?.status == HttpStatusCode.Forbidden) {
                onDismiss()
                break
            }
            val loaded = result.getOrNull() ?: continue
            val pending = messages.filter { it.id.startsWith("optimistic-dm-") }.filterNot { optimistic ->
                loaded.any { it.confirms(optimistic) }
            }
            val persistedHistory = messages.filterNot { it.id.startsWith("optimistic-dm-") }
            messages = (pending + loaded + persistedHistory).distinctBy(ChatMessage::id)
            if (windowInfo.isWindowFocused) {
                loaded.firstOrNull()?.id?.let { runCatching { chatRepository.markChannelRead(channelId, it) } }
            }
        }
    }

    fun sendMessage() {
        val content = draft.text.trim()
        if (!canRead || content.isEmpty() || isSending) return
        val submittedRevision = draft.revision
        isSending = true
        scope.launch {
            error = null
            val optimisticId = "optimistic-dm-${System.currentTimeMillis()}"
            val optimistic = ChatMessage(
                id = optimisticId,
                teamId = null,
                projectId = null,
                channelId = channelId,
                authorId = currentUser?.id ?: -1,
                content = content,
                parentMessageId = null,
                type = MessageType.Text,
                fileUrl = null,
                fileName = null,
                fileSize = null,
                createdAt = null,
                clientMessageId = optimisticId,
            )
            val result = runCatching {
                chatRepository.sendMessage(
                    channelId = channelId,
                    teamId = null,
                    content = content,
                    clientMessageId = optimisticId,
                )
            }
            isSending = false
            if (result.isFailure) {
                error = result.exceptionOrNull()?.userMessage()
                return@launch
            }
            draft.clearIfUnchanged(submittedRevision)
            messages = listOf(optimistic) + messages

            // 서버는 Kafka 큐 등록 직후 응답하므로 저장 완료까지 짧게 재조회한다.
            for (waitMillis in listOf(500L, 1_000L, 2_000L)) {
                delay(waitMillis)
                val loaded = runCatching { chatRepository.getMessages(channelId) }.getOrNull() ?: continue
                val persisted = loaded.any { it.confirms(optimistic) }
                val existingWithoutOptimistic = messages.filterNot { it.id == optimisticId }
                messages = if (persisted) {
                    (loaded + existingWithoutOptimistic).distinctBy(ChatMessage::id)
                } else {
                    (listOf(optimistic) + loaded + existingWithoutOptimistic).distinctBy(ChatMessage::id)
                }
                if (persisted) break
            }
        }
    }

    val peerName = otherUser?.directoryName()
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            otherUser?.let { DirectoryAvatar(it, size = 24) }
            Text(
                text = peerName ?: "다이렉트 메시지",
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (otherUser != null) {
                IconToggleButton(checked = showProfile, onCheckedChange = { showProfile = it }, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.AccountCircle, if (showProfile) "상대 프로필 닫기" else "상대 프로필 열기", Modifier.size(20.dp))
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight().padding(16.dp)) {
                error?.let { ManagementError(it) }
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        !canRead -> {
                            val message = firstPageError
                            if (message == null) {
                                CircularProgressIndicator()
                            } else {
                                ManagementError(message)
                                OutlinedButton(onClick = { openAttempt++ }) { Text("다시 시도") }
                            }
                        }
                        messages.isEmpty() -> WorkspaceEmptyState(
                            Icons.Rounded.ChatBubbleOutline, "아직 메시지가 없습니다", "첫 메시지를 보내 대화를 시작하세요.",
                        )
                        else -> LazyColumn(Modifier.fillMaxSize(), reverseLayout = true) {
                            itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                                val author = if (message.authorId == currentUser?.id) currentUser else otherUser?.takeIf { it.id == message.authorId }
                                MessageLayout(
                                    showHeader = message.startsGroupAfter(messages.getOrNull(index + 1)),
                                    displayName = author?.let { it.nickname ?: it.name } ?: authorLabel(message.authorId, message.webhook),
                                    avatarUrl = message.webhook?.avatarUrl ?: author?.profileImageUrl,
                                    createdAt = message.createdAt,
                                    modifier = Modifier.alpha(if (message.id.startsWith("optimistic-")) 0.55f else 1f),
                                ) {
                                    MessageContent(message)
                                }
                            }
                            if (hasMore) {
                                item(key = "load-older") {
                                    OutlinedButton(
                                        onClick = {
                                            val before = messages.lastOrNull()?.id ?: return@OutlinedButton
                                            scope.launch {
                                                isLoadingMore = true
                                                runCatching { chatRepository.getMessages(channelId, before = before) }
                                                    .onSuccess { older ->
                                                        messages = (messages + older).distinctBy(ChatMessage::id)
                                                        hasMore = older.size == ChatApi.MESSAGE_PAGE_SIZE
                                                    }
                                                    .onFailure { error = it.userMessage() }
                                                isLoadingMore = false
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = !isLoadingMore,
                                    ) { Text(if (isLoadingMore) "불러오는 중…" else "이전 메시지 더 보기") }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                ChatInput(
                    value = draft.text,
                    onValueChange = draft::edit,
                    onSend = ::sendMessage,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = canRead,
                    placeholder = peerName?.let { "@${it}에게 메시지 보내기" } ?: "메시지 보내기",
                    isSending = isSending,
                )
            }
            if (showProfile) otherUser?.let { peer ->
                DirectMessageProfilePanel(
                    peer,
                    Modifier.width(252.dp).fillMaxHeight().padding(top = 8.dp, end = 8.dp, bottom = 8.dp),
                )
            }
        }
    }
}

internal suspend fun fetchFirstDmPage(fetch: suspend () -> List<ChatMessage>): List<ChatMessage> {
    // 새 DM의 참여자 정보가 채팅 서버에 반영되기 전에 첫 조회가 거부될 수 있다.
    for (waitMillis in listOf(1_000L, 2_000L, 4_000L)) {
        try {
            return fetch()
        } catch (e: Exception) {
            val retryable = when (e) {
                is ClientRequestException -> e.response.status == HttpStatusCode.Forbidden
                is ServerResponseException, is IOException -> true
                else -> false
            }
            if (!retryable) throw e
        }
        delay(waitMillis)
    }
    return fetch()
}
