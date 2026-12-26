package com.vjashwin.tripsync.ui

import com.vjashwin.tripsync.data.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileAfterRefreshTest {
    private val saved = UserProfile("me", "Asha", null, "#7B1FA2")
    private val server = saved.copy(name = "Asha K")
    private val renamed = saved.copy(name = "Ash")

    @Test
    fun anOfflineLaunchKeepsTheSavedProfile() {
        assertEquals(ProfileState.Ready(saved), profileAfterRefresh(saved, saved, refreshed = null))
    }

    @Test
    fun onlyAFirstLaunchWithoutAnAnswerIsAnError() {
        assertEquals(ProfileState.Error, profileAfterRefresh(null, null, refreshed = null))
        assertEquals(ProfileState.Ready(server), profileAfterRefresh(null, null, server))
    }

    @Test
    fun aRenameDuringTheRefreshWins() {
        assertEquals(ProfileState.Ready(renamed), profileAfterRefresh(saved, renamed, server))
        assertEquals(ProfileState.Ready(server), profileAfterRefresh(saved, saved, server))
    }
}
