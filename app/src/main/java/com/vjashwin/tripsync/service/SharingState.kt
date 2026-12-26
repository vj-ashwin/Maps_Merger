package com.vjashwin.tripsync.service

/** Whether this phone's location is being shared, and with which trip. */
sealed interface SharingState {
    data object Off : SharingState
    data class Starting(val code: String) : SharingState
    data class On(val code: String) : SharingState

    /** Android or a missing permission stopped sharing from starting. */
    data class Failed(val code: String) : SharingState

    /** The trip that receives the location, if any. */
    val activeCode: String?
        get() = (this as? On)?.code

    /** An old service may stop just after sharing was started again or has failed. */
    fun afterServiceStopped(): SharingState = if (this is On) Off else this
}
