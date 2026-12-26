package com.vjashwin.tripsync.data.rooms

import java.security.SecureRandom

/** New trips get three words. Older trips keep their 6-character codes. */
class RoomCodes(private val words: List<String>) {
    private val wordSet = words.mapTo(HashSet()) { it.uppercase() }
    private val random = SecureRandom()

    fun generate(): String =
        List(WORDS) { words[random.nextInt(words.size)].uppercase() }.joinToString("-")

    /** The code in its stored form, or null unless [input] is exactly one complete code. */
    fun parse(input: String): String? {
        val text = input.trim().uppercase()
        if (text.length == SHORT_LENGTH && text.all { it in ALPHABET }) return text
        val parts = text.split('-', ' ')
        return if (parts.size == WORDS && parts.all { it in wordSet }) {
            parts.joinToString("-")
        } else {
            null
        }
    }

    private companion object {
        const val WORDS = 3
        const val SHORT_LENGTH = 6
        const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    }
}
