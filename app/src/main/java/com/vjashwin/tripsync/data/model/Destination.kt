package com.vjashwin.tripsync.data.model

data class Destination(
    val lat: Double,
    val lng: Double,
    val name: String,
    val setBy: String,
    val setAt: Long,
)

/** A search result or a chosen spot. [name] may be a full address. */
data class Place(val name: String, val lat: Double, val lng: Double) {

    /** The useful start of an address. A bare house number is kept with its street. */
    val title: String
        get() {
            val parts = name.split(", ")
            val first = parts.indexOfFirst { part -> part.count(Char::isLetter) >= 3 }
            return if (first < 0) name else parts.take(first + 1).joinToString()
        }

    val address: String
        get() = name.removePrefix(title).removePrefix(", ")
}
