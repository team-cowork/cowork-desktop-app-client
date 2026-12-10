package com.cowork.desktop.client.feature.main.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cowork.desktop.client.data.repository.ChatRepository
import com.cowork.desktop.client.data.repository.UserRepository
import com.cowork.desktop.client.domain.model.DirectMessageConversation
import com.cowork.desktop.client.domain.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import com.cowork.desktop.client.ui.component.TextButton
import com.cowork.desktop.client.ui.component.CoworkCounter
import com.cowork.desktop.client.ui.icon.PixelIcons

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

    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SidebarAction(PixelIcons.Search, "대화 찾기 또는 시작하기", colors.surfaceContainer) { showSearch = true }
        SidebarAction(Icons.Rounded.Link, "초대 코드로 참여하기", Color.Transparent, onJoinTeam)
        SidebarSectionHeader("다이렉트 메시지", "새 메시지") { showSearch = true }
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
                    val name = user?.directoryName() ?: "알 수 없는 사용자"
                    val selected = dm.channelId == selectedId
                    Surface(
                        selected = selected,
                        onClick = { onOpen(dm.channelId) },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) colors.secondaryContainer else Color.Transparent,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            DirectoryAvatar(user, size = 32)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
                                    color = if (selected || dm.unreadCount > 0) colors.onSurface else colors.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                dm.lastMessage?.content?.takeIf { it.isNotEmpty() }?.let {
                                    Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                                }
                            }
                            if (dm.unreadCount > 0 && dm.channelId != selectedId) {
                                CoworkCounter(dm.unreadCount)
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

@Composable
private fun SidebarAction(icon: ImageVector, label: String, background: Color, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().height(32.dp), color = background, shape = MaterialTheme.shapes.small) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
