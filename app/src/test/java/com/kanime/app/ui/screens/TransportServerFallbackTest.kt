package com.kanime.app.ui.screens

import com.kanime.app.data.plugin.PluginServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Covers the transport-error auto-fallback used when ExoPlayer reports a dead stream
 * (ERROR_CODE_IO_BAD_HTTP_STATUS and friends): the next server must come from the same
 * preference order stream resolution uses, skipping servers that already failed, and the
 * walk must terminate instead of looping.
 */
class TransportServerFallbackTest {

    private fun server(name: String, sourceId: String, type: String = "sub") =
        PluginServer(name = name, sourceId = sourceId, type = type)

    @Test
    fun fallsBackToNextServerInPreferenceOrderSkippingFailedOnes() {
        val servers = listOf(
            server("HD-1", "slug::1::reg::linkA::svA::HD-1"),
            server("HD-2", "slug::1::reg::linkB::svB::HD-2"),
            server("Kiwi Stream (sub)", "kiwi::123::1::17000000::sub::key", type = "sub"),
            server("Vidstream", "slug::1::reg::linkC::svC::Vidstream")
        )

        // Rank order: Vidstream(88) > HD-2/HD-1(88/82 via name ranking inside rank fn) —
        // nextTransportFallbackServer only guarantees: failed entries are skipped and the
        // remaining pick follows preferredServerOrder deterministically.
        val first = nextTransportFallbackServer(servers, emptySet(), "sub")
        val firstOrder = servers.sortedWith(preferredServerOrder("sub"))
        assertEquals(firstOrder.first().sourceId, first!!.sourceId)

        // Mark the first two servers dead; the fallback must return a not-yet-failed one.
        val failed = setOf(firstOrder[0].sourceId, firstOrder[1].sourceId)
        val third = nextTransportFallbackServer(servers, failed, "sub")
        assertEquals(firstOrder[2].sourceId, third!!.sourceId)
    }

    @Test
    fun audioTypeMismatchesAreDemotedBehindMatchingType() {
        val servers = listOf(
            server("HD-1", "slug::1::reg::linkA::svA::HD-1", type = "dub"),
            server("HD-2", "slug::1::reg::linkB::svB::HD-2", type = "sub")
        )

        val picked = nextTransportFallbackServer(servers, emptySet(), "sub")
        assertEquals("slug::1::reg::linkB::svB::HD-2", picked!!.sourceId)
    }

    @Test
    fun exhaustsEveryServerThenReturnsNull() {
        val servers = listOf(
            server("HD-1", "a"),
            server("HD-2", "b"),
            server("Backup", "c")
        )

        var failed = emptySet<String>()
        val pickedOrder = mutableListOf<String>()
        while (true) {
            val next = nextTransportFallbackServer(servers, failed, "sub") ?: break
            pickedOrder.add(next.sourceId)
            failed = failed + next.sourceId
        }

        // Every server is offered exactly once before the walk terminates.
        assertEquals(servers.map { it.sourceId }.sorted(), pickedOrder.sorted())
        assertEquals(servers.size, pickedOrder.size)
        assertNull(nextTransportFallbackServer(servers, failed, "sub"))
    }

    @Test
    fun emptyServerListYieldsNoFallback() {
        assertNull(nextTransportFallbackServer(emptyList(), emptySet(), "sub"))
    }

    @Test
    fun preferredServerOrderMatchesResolveStreamRankingIntent() {
        // Kiwi mirrors must sort behind name-ranked HD servers for the same audio type.
        val servers = listOf(
            server("Kiwi Stream (sub)", "kiwi::1::1::t::sub::k"),
            server("HD-1", "slug::1::reg::l::sv::HD-1")
        )
        val ordered = servers.sortedWith(preferredServerOrder("sub"))
        assertEquals("HD-1", ordered.first().name)
    }
}
