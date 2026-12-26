package com.vjashwin.tripsync.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharingStateTest {
    @Test
    fun aFailureStaysVisibleWhenTheServiceStops() {
        val failed = SharingState.Failed("ABC234")
        assertEquals(failed, failed.afterServiceStopped())
        assertEquals(SharingState.Off, SharingState.On("ABC234").afterServiceStopped())
    }

    @Test
    fun stoppingAnOldServiceDoesNotCancelANewStart() {
        val starting = SharingState.Starting("ABC234")
        assertEquals(starting, starting.afterServiceStopped())
    }

    @Test
    fun onlyARunningServiceCountsAsSharing() {
        assertEquals("ABC234", SharingState.On("ABC234").activeCode)
        assertNull(SharingState.Starting("ABC234").activeCode)
        assertNull(SharingState.Failed("ABC234").activeCode)
    }
}
