package com.kanime.app.data.api

import com.kanime.app.data.repository.AnimeRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CatalogDiskCacheTest {

    @Test
    fun snapshotEncodesAndDecodesWithExpiration() {
        val sample = AnimeRepository.sampleAnimes
        val trending = sample.take(2)
        val airing = sample.drop(1).take(2)
        val seasonal = sample.drop(2).take(2)

        val raw = CatalogDiskCache.encodeSnapshot(
            CatalogDiskCache.Snapshot(
                trending = trending,
                topAiring = airing,
                seasonal = seasonal,
                updatedAtMs = 1_700_000_000_000L
            )
        )

        val fresh = CatalogDiskCache.decodeSnapshot(
            raw = raw,
            maxAgeMs = 86_400_000L,
            nowMs = 1_700_010_000_000L
        )
        assertNotNull(fresh)
        assertEquals(trending.map { it.id }, fresh!!.trending.map { it.id })
        assertEquals(airing.map { it.id }, fresh.topAiring.map { it.id })
        assertEquals(seasonal.map { it.id }, fresh.seasonal.map { it.id })

        val expired = CatalogDiskCache.decodeSnapshot(
            raw = raw,
            maxAgeMs = 86_400_000L,
            nowMs = 1_700_200_000_000L
        )
        assertNull(expired)
    }
}
