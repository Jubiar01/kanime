package com.kanime.app.data.watchtogether

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WatchTogetherChatTest {

    private lateinit var chat: WatchTogetherChat
    private var nowMs = 1_700_000_000_000L
    private var idCounter = 0

    @Before
    fun setup() {
        idCounter = 0
        chat = WatchTogetherChat(
            epochMs = { nowMs },
            idGenerator = { "id-${idCounter++}" },
        )
    }

    @Test
    fun sendValidatesAndTrimsDrafts() {
        assertNull(chat.send(null, "m1", "Me"))
        assertNull(chat.send("", "m1", "Me"))
        assertNull(chat.send("   ", "m1", "Me"))
        assertNull(chat.send("\u0001\u0002\u0007", "m1", "Me"))

        val sent = chat.send("  hello party  ", "m1", "Me")
        assertNotNull(sent)
        assertEquals("hello party", sent!!.text)
        assertTrue(sent.isLocal)
        assertEquals("m1", sent.senderId)
        assertEquals(nowMs, sent.sentAtEpochMs)
        assertEquals(listOf(sent), chat.messages.value)
    }

    @Test
    fun failedSendDoesNotAppendAndClearingRearmsUnread() {
        assertNull(chat.send(" hello ", "m1", "Me") { text ->
            assertEquals("hello", text)
            false
        })
        assertTrue(chat.messages.value.isEmpty())
        chat.setPanelOpen(true)
        chat.clear()
        chat.onIncoming("m2", "Rin", "New room")
        assertEquals(1, chat.unreadCount.value)
    }

    @Test
    fun sendTrimsToMaxLengthAndKeepsOnlyAllowedCharacters() {
        val noisy = "a\u0000b\u0007${"x".repeat(600)}"
        val sent = chat.send(noisy, "m1", "Me")
        assertNotNull(sent)
        assertEquals(500, sent!!.text.length)
        assertFalse(sent.text.contains('\u0000'))
        assertFalse(sent.text.contains('\u0007'))
    }

    @Test
    fun incomingMessagesAreSanitizedAndAttributed() {
        val message = chat.onIncoming("peer_2", "Rin", "  hey there \u0007")
        assertNotNull(message)
        assertFalse(message!!.isLocal)
        assertEquals("peer_2", message.senderId)
        assertEquals("Rin", message.senderNickname)
        assertEquals("hey there", message.text)
    }

    @Test
    fun fifoCapTrimsOldestEntriesAtTwoHundred() {
        repeat(WatchTogetherChat.MAX_MESSAGES + 50) { idx ->
            chat.send("msg $idx", "m1", "Me")
        }
        val messages = chat.messages.value
        assertEquals(WatchTogetherChat.MAX_MESSAGES, messages.size)
        // Oldest 50 dropped; newest kept in order.
        assertEquals("msg 50", messages.first().text)
        assertEquals("msg ${WatchTogetherChat.MAX_MESSAGES + 49}", messages.last().text)
    }

    @Test
    fun unreadCountsIncomingOnlyWhilePanelCollapsedAndResetsOnOpen() {
        chat.send("local", "m1", "Me")
        assertEquals(0, chat.unreadCount.value)

        chat.onIncoming("peer_2", "Rin", "one")
        chat.onIncoming("peer_2", "Rin", "two")
        assertEquals(2, chat.unreadCount.value)

        // Opening the panel marks everything read.
        chat.setPanelOpen(true)
        assertEquals(0, chat.unreadCount.value)
        chat.onIncoming("peer_2", "Rin", "three")
        assertEquals(0, chat.unreadCount.value) // panel still open

        chat.setPanelOpen(false)
        chat.onIncoming("peer_2", "Rin", "four")
        assertEquals(1, chat.unreadCount.value)
    }

    @Test
    fun unreadBadgeCapsAtDisplayLimit() {
        chat.setPanelOpen(false)
        // Exceed both the FIFO cap (200) and the badge display cap (99).
        repeat(WatchTogetherChat.MAX_MESSAGES + 125) {
            chat.onIncoming("peer_2", "Rin", "ping")
        }
        assertEquals(WatchTogetherChat.MAX_UNREAD_DISPLAY, chat.unreadCount.value)
        assertEquals(WatchTogetherChat.MAX_MESSAGES, chat.messages.value.size)
    }

    @Test
    fun reactionsAppendAsCompactRowsAndShareTheCap() {
        chat.onReaction("peer_2", "Rin", "🔥", isLocal = false)
        chat.onReaction("m1", "Me", "😂", isLocal = true)
        chat.onReaction("peer_2", "Rin", "💀", isLocal = false) // not in allowed set -> ignored

        val messages = chat.messages.value
        assertEquals(2, messages.size)
        assertTrue(messages.all { it.isReaction })
        assertEquals("🔥", messages[0].emoji)
        assertTrue(messages[1].isLocal)
        assertEquals("", messages[0].text)
    }

    @Test
    fun clearEmptiesEverything() {
        chat.send("hello", "m1", "Me")
        chat.onIncoming("peer_2", "Rin", "hey")
        chat.setPanelOpen(false)
        chat.onIncoming("peer_2", "Rin", "hey2")
        assertTrue(chat.messages.value.isNotEmpty())
        assertTrue(chat.unreadCount.value > 0)

        chat.clear()
        assertTrue(chat.messages.value.isEmpty())
        assertEquals(0, chat.unreadCount.value)
    }

    @Test
    fun sanitizeDraftMatchesWirePath() {
        assertEquals("clean", chat.sanitizeDraft("clean"))
        assertEquals(500, chat.sanitizeDraft("z".repeat(700)).length)
        assertEquals("", chat.sanitizeDraft(null))
        assertTrue(chat.isValidDraft("hello"))
        assertFalse(chat.isValidDraft("  "))
    }
}
