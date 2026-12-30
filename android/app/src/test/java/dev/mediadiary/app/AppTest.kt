package dev.mediadiary.app

import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppTest {
    @Test
    fun addresses() {
        assertEquals("https://diary.example.org", serverAddress(" diary.example.org/ "))
        assertEquals("https://example.org/diary", serverAddress("example.org/diary"))
        assertEquals("http://192.168.1.5:8420", serverAddress("192.168.1.5:8420"))
        assertEquals("http://nas:8420", serverAddress("nas:8420"))
        assertEquals("http://nas.local", serverAddress("nas.local"))
        assertEquals("https://172.32.0.1", serverAddress("172.32.0.1"))
        assertEquals("http://diary.example.org", serverAddress("http://diary.example.org"))
        assertNull(serverAddress("  "))
        assertNull(serverAddress("ftp://example.org"))
    }

    @Test
    fun queriesLeaveOutEmptyValues() {
        assertEquals("q=a+%26+b&period=all", query("q" to "a & b", "kind" to null, "date" to "", "period" to "all"))
    }

    @Test
    fun unfinishedShows() {
        val shows = json.decodeFromString<List<ShowProgress>>(
            """[{"state":"watching","remaining":3},{"state":"watching","caught_up":true},{"state":"paused","remaining":3},{"state":"watching"}]""",
        )
        assertEquals(listOf(true, false, false, false), shows.map { it.unfinished })
        assertEquals(listOf(false, true, false, false), shows.map { it.done })
    }

    private val info = json.decodeFromString<TitleInfo>(
        """{"entry":{"id":1,"kind":"episode"},"today":"2026-12-30","series":{"media":{"show":{"title":"Dark"}}},
        "episodes":[{"ref":"history/1","season":1,"number":1,"name":"Secrets","media":{"episode":{"number":1}},"plays":1,"watches":[{"id":1,"at":5}]},
        {"ref":"history/2","season":3,"number":1,"plays":1}]}""",
    )

    @Test
    fun guideAndDiaryAreMerged() {
        val guide = json.decodeFromString<Details>(
            """{"seasons":[{"number":0,"episodes":[{"episode_number":1}]},{"number":1,"episodes":[{"episode_number":1,"air_date":"2017-12-01"},
            {"id":7,"name":"Lies","episode_number":2,"air_date":"2026-12-30"},{"episode_number":3,"air_date":"2026-12-31"}]}]}""",
        )
        val seasons = seasons(info, guide)
        assertEquals(listOf(1, 3, 0), seasons.map { it.number })
        val (first, second, third) = seasons[0].rows
        assertTrue(first.watched)
        assertEquals("Secrets", first.name)
        assertTrue(second.aired && !second.watched)
        assertEquals("""{"season":1,"number":2,"title":"Lies","ids":{"tmdb":7}}""", second.media["episode"]!!.jsonObject.toString())
        assertFalse(third.aired)
    }

    @Test
    fun withoutGuideTheDiaryIsShown() {
        assertEquals(listOf(1, 3), seasons(info, null).map { it.number })
        assertTrue(seasons(info, null).all { s -> s.rows.all { it.aired && it.watched } })
    }
}
