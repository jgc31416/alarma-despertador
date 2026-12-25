package com.despertador.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlarmTest {

    private fun readableNameOf(storedName: String) =
        Alarm(hour = 7, minute = 0, audioFileName = storedName).readableAudioFileName

    @Test
    fun fileNamesAreShownUnchanged() {
        for (name in listOf("Morning Song.mp3", "01 - Intro.mp3", "123.mp3", "Artist: Title.mp3", "song")) {
            assertEquals(name, readableNameOf(name))
        }
    }

    @Test
    fun documentPathsAreReducedToTheFileName() {
        assertEquals("song.mp3", readableNameOf("primary:Music/song.mp3"))
        assertEquals("song.mp3", readableNameOf("raw:/storage/emulated/0/Download/song.mp3"))
    }

    @Test
    fun opaqueDocumentIdsHaveNoReadableName() {
        for (id in listOf("msf:1000012345", "audio:42", "1000012345", "acc=1;doc=encoded=abc", "")) {
            assertNull(id, readableNameOf(id))
        }
    }
}
