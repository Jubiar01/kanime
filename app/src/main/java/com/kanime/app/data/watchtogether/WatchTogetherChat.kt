package com.kanime.app.data.watchtogether

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * A single chat-stream entry. Text messages and inline reaction rows share this shape:
 * [emoji] is non-null for compact reaction rows (which carry no text).
 */
@Immutable
data class WatchTogetherChatMessage(
    val id: String,
    val senderId: String,
    val senderNickname: String,
    val text: String = "",
    val emoji: String? = null,
    val sentAtEpochMs: Long = 0L,
    val isLocal: Boolean = false,
) {
    val isReaction: Boolean
        get() = emoji != null
}

/**
 * In-memory party chat. NOTHING is ever persisted to disk (privacy posture matches v1:
 * the whole transcript dies with this object when the party ends).
 *
 * - Sender identity is attached locally from room state; the wire only carries text.
 * - Hard cap of [MAX_MESSAGES] entries, FIFO-trimmed.
 * - [unreadCount] increments while the panel is collapsed and resets on [markAllRead].
 */
class WatchTogetherChat(
    private val epochMs: () -> Long = { System.currentTimeMillis() },
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
) {
    private val _messages = MutableStateFlow<List<WatchTogetherChatMessage>>(emptyList())
    val messages: StateFlow<List<WatchTogetherChatMessage>> = _messages.asStateFlow()

    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    @Volatile
    private var panelOpen: Boolean = false

    /** Sanitizes a draft exactly the way the wire path will (control chars stripped, capped). */
    fun sanitizeDraft(raw: String?): String {
        return WatchTogetherCodes.sanitizePlainText(raw, WatchTogetherProtocol.MAX_CHAT_LENGTH)
    }

    /** A draft is sendable when it is 1..500 chars after sanitization + trim. */
    fun isValidDraft(raw: String?): Boolean {
        return sanitizeDraft(raw).isNotBlank()
    }

    /** Validate once, then append the local echo only if the outgoing message was accepted. */
    fun send(
        rawText: String?,
        senderId: String,
        senderNickname: String,
        enqueue: (String) -> Boolean = { true },
    ): WatchTogetherChatMessage? {
        val text = sanitizeDraft(rawText)
        if (text.isBlank() || !enqueue(text)) return null
        val message = WatchTogetherChatMessage(
            id = idGenerator(),
            senderId = senderId,
            senderNickname = senderNickname,
            text = text,
            sentAtEpochMs = epochMs(),
            isLocal = true,
        )
        append(message)
        return message
    }

    fun onIncoming(
        senderId: String,
        senderNickname: String,
        rawText: String?,
        sentAtEpochMs: Long = epochMs(),
    ): WatchTogetherChatMessage? {
        val text = sanitizeDraft(rawText)
        if (text.isBlank()) return null
        val message = WatchTogetherChatMessage(
            id = idGenerator(),
            senderId = senderId,
            senderNickname = senderNickname,
            text = text,
            sentAtEpochMs = sentAtEpochMs,
            isLocal = false,
        )
        append(message)
        return message
    }

    /** Appends a compact inline reaction row; reactions share the FIFO cap with chat text. */
    fun onReaction(
        senderId: String,
        senderNickname: String,
        emoji: String,
        isLocal: Boolean,
    ) {
        if (emoji !in WatchTogetherProtocol.ALLOWED_REACTION_SET) return
        append(
            WatchTogetherChatMessage(
                id = idGenerator(),
                senderId = senderId,
                senderNickname = senderNickname,
                emoji = emoji,
                sentAtEpochMs = epochMs(),
                isLocal = isLocal,
            ),
        )
    }

    fun setPanelOpen(open: Boolean) {
        panelOpen = open
        if (open) {
            _unreadCount.value = 0
        }
    }

    fun markAllRead() {
        _unreadCount.value = 0
    }

    fun clear() {
        panelOpen = false
        _messages.value = emptyList()
        _unreadCount.value = 0
    }

    private fun append(message: WatchTogetherChatMessage) {
        val current = _messages.value
        val first = (current.size + 1 - MAX_MESSAGES).coerceAtLeast(0)
        _messages.value = buildList(current.size - first + 1) {
            for (index in first until current.size) add(current[index])
            add(message)
        }
        if (!message.isLocal && !panelOpen) {
            _unreadCount.value = (_unreadCount.value + 1).coerceAtMost(MAX_UNREAD_DISPLAY)
        }
    }

    companion object {
        const val MAX_MESSAGES = 200
        const val MAX_UNREAD_DISPLAY = 99
    }
}
