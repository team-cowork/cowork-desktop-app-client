package com.cowork.desktop.client.feature.main.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cowork.desktop.client.data.repository.ChatRepository
import com.cowork.desktop.client.data.repository.UserRepository
import com.cowork.desktop.client.domain.model.DirectMessageConversation
import com.cowork.desktop.client.domain.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.koin.compose.koinInject

@Composable
internal fun DirectMessageSidebar(
    selectedId: Long?,
    currentUserId: Long?,
    onOpen: (Long) -> Unit,
    onJoinTeam: () -> Unit,
    modifier: Modifier = Modifier,
    chatRepository: ChatRepository = koinInject(),
    userRepository: UserRepository = koinInject(),
) {
    var conversations by remember { mutableStateOf<List<DirectMessageConversation>?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var showSearch by remember { mutableStateOf(false) }

    LaunchedEffect(selectedId, retry, currentUserId) {
        while (true) {
            try {
                conversations = chatRepository.getDms()
                failed = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                conversations = null
                failed = true
            }
            delay(30_000)
        }
    }

    Column(modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedButton(onClick = { showSearch = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Search, contentDescription = null)
            Text("대화 찾기 또는 시작하기")
        }
        TextButton(onClick = onJoinTeam) {
            Icon(Icons.Rounded.Link, contentDescription = null)
            Text("초대 코드로 참여하기")
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("다이렉트 메시지", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            IconButton(onClick = { showSearch = true }) {
                Icon(Icons.Rounded.Add, contentDescription = "새 메시지")
            }
        }
        val rows = conversations
        when {
            failed -> {
                Text("대화를 불러오지 못했습니다")
                TextButton(onClick = { retry++ }) { Text("다시 시도") }
            }
            rows == null -> CircularProgressIndicator(Modifier.size(22.dp))
            rows.isEmpty() -> {
                Text("대화가 없습니다")
                TextButton(onClick = { showSearch = true }) { Text("메시지 보내기") }
            }
            else -> LazyColumn {
                items(rows, key = { it.channelId }) { dm ->
                    val user by produceState<UserProfile?>(null, dm.otherUserId) {
                        value = dm.otherUserId?.let { userRepository.getUserProfile(it) }
                    }
                    val name = user?.let { it.nickname ?: it.name } ?: "알 수 없는 사용자"
                    Surface(
                        selected = dm.channelId == selectedId,
                        onClick = { onOpen(dm.channelId) },
                        shape = MaterialTheme.shapes.medium,
                        color = if (dm.channelId == selectedId) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DirectoryAvatar(user, size = 32)
                            Column(Modifier.weight(1f)) {
                                Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                dm.lastMessage?.content?.takeIf { it.isNotEmpty() }?.let {
                                    Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                            if (dm.unreadCount > 0 && dm.channelId != selectedId) {
                                Badge { Text(if (dm.unreadCount > 99) "99+" else dm.unreadCount.toString()) }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showSearch) {
        NewDirectMessageDialog(currentUserId, onDismiss = { showSearch = false }, onOpen = {
            showSearch = false
            onOpen(it)
        })
    }
}
