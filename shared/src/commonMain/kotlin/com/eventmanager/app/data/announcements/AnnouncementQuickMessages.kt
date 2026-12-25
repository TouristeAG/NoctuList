package com.eventmanager.app.data.announcements

/**
 * The quick messages offered in the send window, synced for the whole organisation as one text
 * with a message per line. Blank means "never edited": each device shows the default list in its
 * own language. A list emptied on purpose is stored as a single line break.
 */
object AnnouncementQuickMessages {
    const val MAX_COUNT = 12
    const val MAX_LENGTH = 40

    fun decode(raw: String): List<String>? {
        if (raw.isBlank() && !raw.contains('\n')) return null
        return raw.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun encode(list: List<String>): String =
        if (list.isEmpty()) "\n" else list.joinToString("\n")

    fun add(list: List<String>, text: String): List<String> {
        val clean = text.replace('\r', ' ').replace('\n', ' ').split(' ').filter { it.isNotEmpty() }.joinToString(" ").take(MAX_LENGTH).trim()
        if (clean.isEmpty() || list.size >= MAX_COUNT) return list
        if (list.any { it.equals(clean, ignoreCase = true) }) return list
        return list + clean
    }

    fun remove(list: List<String>, text: String): List<String> = list.filterNot { it == text }
}
