package com.despertador.domain.model

data class Alarm(
    val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val daysOfWeek: Set<DayOfWeek> = emptySet(),
    val isEnabled: Boolean = true,
    val cachedAudioPath: String = "",
    val audioFileName: String = "",
    val sha256Hash: String = "",
    val vibrate: Boolean = false
) {
    val isRecurring: Boolean
        get() = daysOfWeek.isNotEmpty()

    val formattedTime: String
        get() = "%02d:%02d".format(hour, minute)

    /** The sound's file name to show the user, or null if only a document ID was stored. */
    val readableAudioFileName: String?
        get() = readableAudioFileName(audioFileName)
}

private val DOCUMENT_ID = Regex("""([A-Za-z_]+:)?\d+|acc=.*""")

/**
 * Alarms saved by early versions hold the picker's document ID instead of the file name:
 * either opaque ("msf:1000012345") or a path ("primary:Music/song.mp3").
 */
fun readableAudioFileName(storedName: String): String? =
    storedName.substringAfterLast('/').takeUnless { it.isBlank() || DOCUMENT_ID.matches(it) }
