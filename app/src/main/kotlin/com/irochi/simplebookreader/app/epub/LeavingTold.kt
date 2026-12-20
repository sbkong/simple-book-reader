package com.irochi.simplebookreader.app.epub

import com.irochi.simplebookreader.domain.reading.EpubLocation
import kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * A session that tells, each time its pages are sent to another place of the book, that they are
 * about to leave where they are. The engine goes there in its own time and says where it is only
 * afterwards; until then nothing says the pages have changed. A turn of the pages is not told of
 * here: whoever turns them knows whether they went.
 */
internal class LeavingTold(private val session: EpubSession) : EpubSession by session {
    private val left = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = DROP_OLDEST)
    override val leaving: Flow<Unit> = left

    override fun goTo(target: String) = leavingTo { session.goTo(target) }

    override fun goToProgress(progress: Float) = leavingTo { session.goToProgress(progress) }

    override fun returnTo(place: EpubLocation) = leavingTo { session.returnTo(place) }

    override val finding: EpubFinding = object : EpubFinding by session.finding {
        override fun showFound(place: EpubLocation) = leavingTo { session.finding.showFound(place) }
    }

    private fun leavingTo(go: () -> Unit) {
        check(left.tryEmit(Unit))
        go()
    }
}
