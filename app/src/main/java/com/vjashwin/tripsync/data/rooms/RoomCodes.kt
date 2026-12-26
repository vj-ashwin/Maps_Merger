package com.vjashwin.tripsync.data.rooms

import java.security.SecureRandom

object RoomCodes {
    const val LENGTH = 6

    // No 0/O or 1/I. The database rules in README.md accept the same characters.
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    private val random = SecureRandom()

    fun generate(): String =
        buildString { repeat(LENGTH) { append(ALPHABET[random.nextInt(ALPHABET.length)]) } }

    /** Cleans up typed input. Characters that can never be in a code are dropped. */
    fun normalise(input: String): String =
        input.uppercase().filter { it in ALPHABET }.take(LENGTH)
}
