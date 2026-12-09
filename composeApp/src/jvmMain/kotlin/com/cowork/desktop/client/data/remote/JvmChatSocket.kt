package com.cowork.desktop.client.data.remote

import com.cowork.desktop.client.domain.model.ChatAttachment
import com.cowork.desktop.client.domain.model.ChatEmbed
import com.cowork.desktop.client.domain.model.ChatMessage
import com.cowork.desktop.client.domain.model.ChatReaction
import com.cowork.desktop.client.domain.model.MentionedChatMessage
import com.cowork.desktop.client.domain.model.WebhookAuthor
import com.cowork.desktop.client.data.network.CoworkPinnedTrustManager
import io.socket.client.IO
import io.socket.client.Socket
import io.socket.engineio.client.transports.WebSocket
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.security.SecureRandom
import javax.net.ssl.SSLContext

class JvmChatSocket(
    // 소켓마다 새로 만들지 않고 재연결 간에 공유한다. 전역 IO.setDefaultOkHttp*Factory도 건드리지 않는다.
    private val httpClient: OkHttpClient = pinnedOkHttpClient(),
) : ChatSocket {

    private val lock = Any()
    @Volatile private var socket: Socket? = null
    @Volatile private var eventCallback: ((ChatSocketEvent) -> Unit)? = null
    @Volatile private var currentUserId: Long? = null
    internal val joinedChannelIds: MutableSet<Long> = ConcurrentHashMap.newKeySet()
    internal val joinedTeamIds: MutableSet<Long> = ConcurrentHashMap.newKeySet()

    override val isConnected: Boolean
        get() = socket?.connected() == true

    /** 토큰이 바뀌면 다시 호출한다. Gateway는 handshake의 Authorization 헤더만 검증하므로 새 소켓을 만든다. */
    override fun connectWithEvents(
        wsBaseUrl: String,
        token: String,
        onEvent: (ChatSocketEvent) -> Unit,
    ) = synchronized(lock) {
        disposeSocket()
        eventCallback = onEvent
        currentUserId = parseJwtSubject(token)

        val opts = IO.Options.builder()
            .setForceNew(true)
            .setPath("/ws/chat")
            // Gateway의 /ws/chat/** 라우트는 ws:// upstream이라 HTTP polling으로 시작하면 연결되지 않는다.
            .setTransports(arrayOf(WebSocket.NAME))
            .setExtraHeaders(mapOf("Authorization" to listOf("Bearer $token")))
            .build()
            .apply {
                callFactory = httpClient
                webSocketFactory = httpClient
            }

        val nextSocket = IO.socket("${wsBaseUrl.trimEnd('/')}/chat", opts)
        socket = nextSocket
        registerListeners(nextSocket)
        nextSocket.connect()
        Unit
    }

    override fun disconnect() {
        val callback = synchronized(lock) {
            val callback = eventCallback
            disposeSocket()
            joinedChannelIds.clear()
            joinedTeamIds.clear()
            currentUserId = null
            eventCallback = null
            callback
        }
        callback?.invoke(ChatSocketEvent.Disconnected("io client disconnect"))
    }

    override fun joinChannel(channelId: Long) {
        joinedChannelIds += channelId
        socket.takeIf { it?.connected() == true }?.emitChannel("join", channelId)
    }

    override fun leaveChannel(channelId: Long) {
        joinedChannelIds -= channelId
        socket.takeIf { it?.connected() == true }?.emitChannel("leave", channelId)
    }

    override fun joinTeam(teamId: Long) {
        joinedTeamIds += teamId
        socket.takeIf { it?.connected() == true }?.emitTeam("join:team", teamId)
    }

    override fun leaveTeam(teamId: Long) {
        joinedTeamIds -= teamId
        socket.takeIf { it?.connected() == true }?.emitTeam("leave:team", teamId)
    }

    override fun startTyping(channelId: Long) {
        socket.takeIf { it?.connected() == true }?.emitChannel("typing:start", channelId)
    }

    override fun stopTyping(channelId: Long) {
        socket.takeIf { it?.connected() == true }?.emitChannel("typing:stop", channelId)
    }

    private fun registerListeners(target: Socket) {
        target.on(Socket.EVENT_CONNECT) {
            if (socket !== target) return@on
            joinedChannelIds.forEach { target.emitChannel("join", it) }
            joinedTeamIds.forEach { target.emitTeam("join:team", it) }
            emit(target, ChatSocketEvent.Connected)
        }
        target.on(Socket.EVENT_DISCONNECT) { args ->
            emit(target, ChatSocketEvent.Disconnected(args.firstOrNull()?.toString()))
        }
        target.on(Socket.EVENT_CONNECT_ERROR) { args ->
            emit(
                target,
                ChatSocketEvent.ConnectionError(args.firstOrNull().toErrorMessage("연결에 실패했습니다.")),
            )
        }
        target.on("error") { args ->
            emit(target, ChatSocketEvent.ServerError(args.firstOrNull().toErrorMessage("소켓 오류가 발생했습니다.")))
        }
        target.on("exception") { args ->
            emit(target, ChatSocketEvent.ServerError(args.firstOrNull().toErrorMessage("서버가 요청을 거부했습니다.")))
        }

        SERVER_EVENTS.forEach { name ->
            target.onJson(name) { json ->
                if (socket === target) handleServerEvent(name, json)?.let { emit(target, it) }
            }
        }
    }

    /** 서버 이벤트를 해석한다. 접근이 회수된 룸은 재연결 때 다시 join하지 않도록 지운다. */
    internal fun handleServerEvent(name: String, json: JSONObject): ChatSocketEvent? = when (name) {
        "message" -> parseMessage(json)?.let(ChatSocketEvent::MessageReceived)
        "message:embeds:updated" -> json.stringOrNull("messageId")?.let { id ->
            json.optJSONArray("embeds")?.let { ChatSocketEvent.MessageEmbedsUpdated(id, it.toEmbeds()) }
        }
        "message:edited" -> json.stringOrNull("messageId")?.let {
            ChatSocketEvent.MessageEdited(
                messageId = it,
                content = json.optString("content"),
                editedAt = json.stringOrNull("editedAt"),
            )
        }
        "message:deleted" -> json.stringOrNull("messageId")?.let(ChatSocketEvent::MessageDeleted)
        "message:pinned", "message:unpinned" -> {
            val messageId = json.stringOrNull("messageId")
            val channelId = json.longOrNull("channelId")
            when {
                messageId == null || channelId == null -> null
                name == "message:pinned" -> ChatSocketEvent.MessagePinned(messageId, channelId)
                else -> ChatSocketEvent.MessageUnpinned(messageId, channelId)
            }
        }
        "message:reaction:added" -> parseReactionEvent(json, added = true)
        "message:reaction:removed" -> parseReactionEvent(json, added = false)
        "typing" -> {
            val channelId = json.longOrNull("channelId")
            val userId = json.longOrNull("userId")
            if (channelId == null || userId == null) null
            else ChatSocketEvent.Typing(channelId, userId, json.optBoolean("isTyping"))
        }
        "channel:created" -> parseChannel(json)?.let(ChatSocketEvent::ChannelCreated)
        "channel:updated" -> parseChannel(json)?.let(ChatSocketEvent::ChannelUpdated)
        "channel:deleted" -> {
            val channelId = json.longOrNull("channelId")
            val teamId = json.longOrNull("teamId")
            if (channelId == null || teamId == null) null else ChatSocketEvent.ChannelDeleted(channelId, teamId)
        }
        "channel:access:revoked" -> json.longOrNull("channelId")?.let {
            joinedChannelIds -= it
            ChatSocketEvent.ChannelAccessRevoked(it)
        }
        "team:access:revoked" -> json.longOrNull("teamId")?.let {
            joinedTeamIds -= it
            ChatSocketEvent.TeamAccessRevoked(it)
        }
        "thread:created" -> parseThread(json)?.let(ChatSocketEvent::ThreadCreated)
        "thread:updated" -> parseThread(json)?.let(ChatSocketEvent::ThreadUpdated)
        "thread:rejected" -> {
            val id = json.longOrNull("id")
            val channelId = json.longOrNull("channelId")
            val parentMessageId = json.stringOrNull("parentMessageId")
            if (id == null || channelId == null || parentMessageId == null) null
            else ChatSocketEvent.ThreadRejected(id, channelId, parentMessageId)
        }
        "project:created" -> parseProject(json)?.let(ChatSocketEvent::ProjectCreated)
        "project:updated" -> parseProject(json)?.let(ChatSocketEvent::ProjectUpdated)
        "project:deleted" -> {
            val projectId = json.longOrNull("projectId")
            val teamId = json.longOrNull("teamId")
            if (projectId == null || teamId == null) null else ChatSocketEvent.ProjectDeleted(projectId, teamId)
        }
        "member:joined", "member:role:updated" -> {
            val channelId = json.longOrNull("channelId")
            val userId = json.longOrNull("userId")
            val teamId = json.longOrNull("teamId")
            val role = json.stringOrNull("role")
            when {
                channelId == null || userId == null -> null
                name == "member:joined" -> ChatSocketEvent.MemberJoined(channelId, teamId, userId, role)
                else -> ChatSocketEvent.MemberRoleUpdated(channelId, teamId, userId, role)
            }
        }
        "member:left" -> {
            val channelId = json.longOrNull("channelId")
            val userId = json.longOrNull("userId")
            if (channelId == null || userId == null) null
            else ChatSocketEvent.MemberLeft(channelId, json.longOrNull("teamId"), userId)
        }
        "channel:unread:updated" -> json.longOrNull("channelId")?.let {
            ChatSocketEvent.ChannelUnreadUpdated(channelId = it, unreadCount = json.optInt("unreadCount"))
        }
        else -> null
    }

    private fun parseMessage(json: JSONObject): ChatMessage? = runCatching {
        val attachments = json.arrayOrEmpty("attachments").mapObjects { attachment ->
            ChatAttachment(
                name = attachment.optString("name"),
                objectKey = attachment.stringOrNull("objectKey"),
                size = attachment.optLong("size"),
                mimeType = attachment.optString("mimeType"),
                spoiler = attachment.optBoolean("spoiler"),
            )
        }
        val reactions = json.arrayOrEmpty("reactions").mapObjects { reaction ->
            val userIds = reaction.arrayOrEmpty("userIds").mapLongs()
            ChatReaction(
                emoji = reaction.optString("emoji"),
                count = reaction.intOrNull("count") ?: userIds.size,
                myReaction = if (reaction.has("myReaction")) {
                    reaction.optBoolean("myReaction")
                } else {
                    currentUserId in userIds
                },
            )
        }
        val firstAttachment = attachments.firstOrNull()

        ChatMessage(
            id = json.stringOrNull("_id") ?: json.stringOrNull("id") ?: return null,
            teamId = json.longOrNull("teamId"),
            projectId = json.longOrNull("projectId"),
            channelId = json.longOrNull("channelId") ?: return null,
            // 웹훅 메시지는 authorId가 null이고 webhook으로 작성자를 알린다.
            authorId = json.longOrNull("authorId"),
            content = json.optString("content"),
            parentMessageId = json.stringOrNull("parentMessageId"),
            threadId = json.longOrNull("threadId"),
            type = json.optString("type").toMessageType(),
            fileUrl = null,
            fileName = json.stringOrNull("fileName") ?: firstAttachment?.name,
            fileSize = json.longOrNull("fileSize") ?: firstAttachment?.size,
            createdAt = json.stringOrNull("createdAt"),
            attachments = attachments,
            reactions = reactions,
            embeds = json.arrayOrEmpty("embeds").toEmbeds(),
            isEdited = json.optBoolean("isEdited"),
            isPinned = json.optBoolean("isPinned"),
            clientMessageId = json.stringOrNull("clientMessageId"),
            mentions = json.arrayOrEmpty("mentions").mapLongs(),
            mentionedMessage = json.objectOrNull("mentionedMessage")?.toMentionedMessage(),
            updatedAt = json.stringOrNull("updatedAt"),
            webhook = json.objectOrNull("webhook")?.toWebhookAuthor(),
        )
    }.getOrNull()

    private fun parseReactionEvent(json: JSONObject, added: Boolean): ChatSocketEvent? {
        val messageId = json.stringOrNull("messageId") ?: return null
        val channelId = json.longOrNull("channelId") ?: return null
        val emoji = json.stringOrNull("emoji") ?: return null
        val userId = json.longOrNull("userId") ?: return null
        val count = json.optInt("count")
        return if (added) {
            ChatSocketEvent.ReactionAdded(messageId, channelId, emoji, userId, count)
        } else {
            ChatSocketEvent.ReactionRemoved(messageId, channelId, emoji, userId, count)
        }
    }

    private fun parseChannel(json: JSONObject): ChatSocketChannel? {
        val channelId = json.longOrNull("channelId") ?: return null
        val teamId = json.longOrNull("teamId") ?: return null
        return ChatSocketChannel(
            channelId = channelId,
            teamId = teamId,
            name = json.optString("name"),
            type = json.optString("type"),
            viewType = json.optString("viewType"),
            description = json.stringOrNull("description"),
            isPrivate = json.optBoolean("isPrivate"),
            projectId = json.longOrNull("projectId"),
            position = json.optInt("position"),
            archived = json.optBoolean("archived"),
        )
    }

    private fun parseThread(json: JSONObject): ChatSocketThread? {
        val id = json.longOrNull("id") ?: return null
        val channelId = json.longOrNull("channelId") ?: return null
        val parentMessageId = json.stringOrNull("parentMessageId") ?: return null
        val createdBy = json.longOrNull("createdBy") ?: return null
        return ChatSocketThread(
            id = id,
            channelId = channelId,
            name = json.optString("name"),
            parentMessageId = parentMessageId,
            isArchived = json.optBoolean("isArchived"),
            createdBy = createdBy,
        )
    }

    private fun parseProject(json: JSONObject): ChatSocketProject? {
        val projectId = json.longOrNull("projectId") ?: return null
        val teamId = json.longOrNull("teamId") ?: return null
        return ChatSocketProject(
            projectId = projectId,
            teamId = teamId,
            name = json.optString("name"),
            description = json.stringOrNull("description"),
            status = json.optString("status"),
            createdBy = json.longOrNull("createdBy"),
            position = json.optInt("position"),
        )
    }

    private fun emit(target: Socket, event: ChatSocketEvent) {
        val callback = eventCallback
        if (socket === target) callback?.invoke(event)
    }

    private fun disposeSocket() {
        val previous = socket ?: return
        socket = null
        previous.off()
        previous.disconnect()
    }

    private fun parseJwtSubject(token: String): Long? = runCatching {
        val payload = token.split('.').getOrNull(1) ?: return null
        val decoded = Base64.getUrlDecoder().decode(payload)
        JSONObject(decoded.toString(Charsets.UTF_8)).opt("sub")?.toString()?.toLongOrNull()
    }.getOrNull()
}

private val SERVER_EVENTS = listOf(
    "message", "message:edited", "message:deleted", "message:pinned", "message:unpinned",
    "message:embeds:updated", "message:reaction:added", "message:reaction:removed", "typing",
    "channel:created", "channel:updated", "channel:deleted", "channel:access:revoked", "team:access:revoked",
    "thread:created", "thread:updated", "thread:rejected",
    "project:created", "project:updated", "project:deleted",
    "member:joined", "member:left", "member:role:updated", "channel:unread:updated",
)

private fun pinnedOkHttpClient(): OkHttpClient {
    val sslContext = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(CoworkPinnedTrustManager), SecureRandom())
    }
    return OkHttpClient.Builder()
        .sslSocketFactory(sslContext.socketFactory, CoworkPinnedTrustManager)
        .build()
}

private fun Socket.emitChannel(event: String, channelId: Long) {
    emit(event, JSONObject().put("channelId", channelId))
}

private fun Socket.emitTeam(event: String, teamId: Long) {
    emit(event, JSONObject().put("teamId", teamId))
}

private fun Socket.onJson(event: String, callback: (JSONObject) -> Unit) {
    on(event) { args ->
        (args.firstOrNull() as? JSONObject)?.let(callback)
    }
}

private fun JSONObject.stringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val value = opt(key)
    return when (value) {
        is JSONObject -> value.optString("\$oid").takeIf(String::isNotEmpty) ?: value.toString()
        else -> value?.toString()?.takeIf(String::isNotEmpty)
    }
}

private fun JSONObject.longOrNull(key: String): Long? {
    if (!has(key) || isNull(key)) return null
    val value = opt(key)
    return when (value) {
        is Number -> value.toLong()
        else -> value?.toString()?.toLongOrNull()
    }
}

private fun JSONObject.intOrNull(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    val value = opt(key)
    return when (value) {
        is Number -> value.toInt()
        else -> value?.toString()?.toIntOrNull()
    }
}

private fun JSONObject.objectOrNull(key: String): JSONObject? {
    if (!has(key) || isNull(key)) return null
    return optJSONObject(key)
}

private fun JSONObject.arrayOrEmpty(key: String): JSONArray =
    optJSONArray(key) ?: JSONArray()

private fun JSONArray.toEmbeds(): List<ChatEmbed> = mapObjects { embed ->
    embed.stringOrNull("url")?.let { url ->
        ChatEmbed(
            url = url,
            siteName = embed.stringOrNull("siteName"),
            title = embed.stringOrNull("title"),
            description = embed.stringOrNull("description"),
            imageUrl = embed.stringOrNull("imageUrl"),
            color = embed.stringOrNull("color"),
        )
    }
}.filterNotNull()

private fun JSONArray.mapLongs(): List<Long> = buildList {
    repeat(length()) { index ->
        val value = opt(index)
        when (value) {
            is Number -> add(value.toLong())
            else -> value?.toString()?.toLongOrNull()?.let(::add)
        }
    }
}

private inline fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> = buildList {
    repeat(length()) { index ->
        optJSONObject(index)?.let { add(transform(it)) }
    }
}

private fun JSONObject.toMentionedMessage(): MentionedChatMessage? {
    val id = stringOrNull("_id") ?: stringOrNull("id") ?: return null
    return MentionedChatMessage(
        id = id,
        authorId = longOrNull("authorId"),
        content = optString("content"),
        type = optString("type").toMessageType(),
        createdAt = stringOrNull("createdAt"),
        webhook = objectOrNull("webhook")?.toWebhookAuthor(),
    )
}

private fun JSONObject.toWebhookAuthor(): WebhookAuthor? {
    val id = longOrNull("id") ?: return null
    return WebhookAuthor(id = id, name = optString("name"), avatarUrl = stringOrNull("avatarUrl"))
}

private fun Any?.toErrorMessage(fallback: String): String = when (this) {
    is JSONObject -> optString("message").takeIf(String::isNotEmpty) ?: toString()
    is Throwable -> message ?: toString()
    null -> fallback
    else -> toString().takeIf(String::isNotEmpty) ?: fallback
}
