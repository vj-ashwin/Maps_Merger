package com.vjashwin.tripsync.data.model

object MemberColors {
    // The database rules in README.md list the same values.
    val palette = listOf(
        "#D32F2F",
        "#1976D2",
        "#388E3C",
        "#F57C00",
        "#7B1FA2",
        "#C2185B",
        "#5D4037",
        "#455A64",
    )

    fun forUid(uid: String): String = palette[uid.hashCode().mod(palette.size)]
}
