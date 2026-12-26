package com.vjashwin.tripsync.data.model

data class RecentTrip(val code: String, val name: String, val lastOpened: Long) {
    companion object {
        const val LIMIT = 5

        /** Newest first, one entry per code. */
        fun merge(first: List<RecentTrip>, second: List<RecentTrip>): List<RecentTrip> =
            (first + second)
                .sortedByDescending { it.lastOpened }
                .distinctBy { it.code }
                .take(LIMIT)
    }
}
