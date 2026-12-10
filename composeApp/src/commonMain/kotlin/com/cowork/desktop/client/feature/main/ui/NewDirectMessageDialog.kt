package com.cowork.desktop.client.feature.main.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import com.cowork.desktop.client.data.repository.ChannelRepository
import com.cowork.desktop.client.data.repository.UserRepository
import com.cowork.desktop.client.domain.model.UserProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import com.cowork.desktop.client.ui.component.TextButton

@Composable
internal fun NewDirectMessageDialog(
    currentUserId: Long?,
    onDismiss: () -> Unit,
    onOpen: (Long) -> Unit,
    users: UserRepository = koinInject(),
    channels: ChannelRepository = koinInject(),
) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<UserProfile>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var opening by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(query.trim(), retry, currentUserId) {
        results = null
        error = null
        if (query.isNotBlank()) delay(280)
        try {
            val self = currentUserId ?: users.getMyProfile()?.id ?: error("현재 사용자를 확인할 수 없습니다")
            results = users.loadDirectoryPage(query.trim(), page = 1).items.filter { it.id != self }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "사용자를 불러오지 못했습니다"
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("메시지 보내기") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(50) },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    label = { Text("사용자 검색") },
                    placeholder = { Text("이름으로 검색하세요") },
                    singleLine = true,
                )
                LaunchedEffect(Unit) { focus.requestFocus() }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                val candidates = results
                when {
                    candidates == null && error != null -> TextButton(onClick = { retry++ }) { Text("다시 시도") }
                    candidates == null -> CircularProgressIndicator(Modifier.size(24.dp))
                    candidates.isEmpty() -> Text("검색 결과가 없습니다")
                    else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                        items(candidates, key = { it.id }) { user ->
                            val name = user.nickname ?: user.name
                            Surface(onClick = {
                                if (opening) return@Surface
                                opening = true
                                scope.launch {
                                    try {
                                        onOpen(channels.openDirectMessage(user.id))
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        error = "대화를 열지 못했습니다"
                                    } finally {
                                        opening = false
                                    }
                                }
                            }, enabled = !opening) {
                                Row(
                                    Modifier.fillMaxWidth().padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DirectoryAvatar(user, size = 32)
                                    Column {
                                        Text(name)
                                        Text(user.email, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}
