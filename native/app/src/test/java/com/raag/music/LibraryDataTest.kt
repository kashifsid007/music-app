package com.raag.music

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LibraryDataTest {
    @Test fun oldLibraryEntriesSurviveTheUpgrade() {
        val old=JSONObject("""{"url":"content://audio/3","title":"पुराना गीत","artist":"A","liked":true}""")
        val restored=trackFromJson(old)
        assertEquals("पुराना गीत",restored.title)
        assertTrue(restored.local)
        assertTrue(restored.liked)
        assertEquals(0L,restored.lastPlayedAt)
        assertEquals(emptyList<Track>(),recentTracks(listOf(restored)))
    }
    @Test fun historyUsesActualPlaybackTimesAndKeepsMetadata() {
        val favourite=Track("https://source/song","Song","Artist",liked=true,artwork="https://source/art",lastPlayedAt=42,playCount=3,updatedAt=42)
        val restored=trackFromJson(JSONObject(favourite.toJson().toString()))
        assertEquals(favourite,restored)
        assertEquals(listOf(favourite),recentTracks(listOf(Track("content://new","Never played"),favourite)))
    }
    @Test fun searchesAreBoundedAndRepeatedQueriesMoveToTheFront() {
        val old=(1..12).map {"Song $it"}
        val next=rememberSearch(old,"  SONG 5  ")
        assertEquals("SONG 5",next.first())
        assertEquals(12,next.size)
        assertEquals(1,next.count {it.equals("Song 5",true)})
        assertFalse(rememberSearch(next,"New query").contains("Song 12"))
    }
}
