package dev.vishnuv.realitycheck.ui.onboarding

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

// Screens say when the user has just been pleased; MainActivity decides (reviewDue) whether Play's review follows.
// A moment while no screen is in front is dropped.
@Singleton
class HappyMoments @Inject constructor() {
    private val _moments = MutableSharedFlow<HappyMoment>(extraBufferCapacity = 4, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val moments: SharedFlow<HappyMoment> = _moments.asSharedFlow()

    fun happened(moment: HappyMoment) {
        _moments.tryEmit(moment)
    }
}
