package com.kanime.app.data.stats

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.kanime.app.data.model.Anime
import com.kanime.app.data.manga.Manga
import com.kanime.app.data.manga.ReadingSeries
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActivityDatabaseTest {
    @Test fun linkedMangaSourcesDeduplicateWithoutChangingAnimeWithSameId() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val anime = Anime("a","A","","",0.0,12,"","Completed","",2026,
            emptyList(),"","","",malId = 42)
        val first = ReadingSeries("a", "first", Manga("one","Title",mal = 42), true)
        val second = ReadingSeries("a", "second", Manga("two","Title",aniList = 77,mal = 42), true)
        ActivityDatabase(context).use { helper ->
            helper.writableDatabase.atomic {
                complete("2026-01-01","episode",identify(anime),"12")
                complete("2026-01-01","chapter",identifyReading(first),"12.5")
                complete("2026-01-02","chapter",identifyReading(second),"12.5")
                assertEquals("al:77",identifyReading(first))
                assertEquals("mal:42",identify(anime))
                rawQuery("SELECT series,day FROM completed WHERE kind='chapter'",null).use {
                    assertEquals(1,it.count)
                    assertTrue(it.moveToFirst())
                    assertEquals("al:77",it.getString(0))
                    assertEquals("2026-01-01",it.getString(1))
                }
            }
        }
    }

    @Test fun enrichmentAndRepeatCompletionsPreserveFirstDate() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val anime = Anime("a","A","","",0.0,12,"","Completed","",2026,
            listOf("Comedy","Comedy"),"Studio","","")
        ActivityDatabase(context).use { helper ->
            val db = helper.writableDatabase
            db.atomic {
                val old = identify(anime)
                for (seq in listOf(1L, 1L, 2L, 1L)) {
                    if (acceptCheckpoint("session",seq)) addTime("2025-12-31",old,15000)
                }
                complete("2025-12-31","episode",old,"1")
                val key = identify(anime.copy(anilistId=123))
                assertEquals("al:123",key)
                complete("2026-01-01","episode",key,"1")
                complete("2026-01-02","episode",key,"1")
                repeat(3) { complete("2026-01-01","chapter",key,"1") }
                rawQuery("SELECT series,ms FROM daily",null).use {
                    assertTrue(it.moveToFirst())
                    assertEquals(key,it.getString(0))
                    assertEquals(30000L,it.getLong(1))
                }
                rawQuery("SELECT day FROM completed ORDER BY day",null).use {
                    assertEquals(3,it.count)
                    assertTrue(it.moveToLast())
                    assertEquals("2026-01-01",it.getString(0))
                }
            }
        }
    }
}
