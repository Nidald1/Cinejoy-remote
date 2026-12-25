package com.nedal.cinejoyremote.ui

/**
 * One-shot handoff from an accepted Seerr request to the title page: the shell
 * drops the showId here before navigating, and the title page queues its first
 * unfinished episode for link lookup as soon as the episodes are in. Same
 * pattern as SharedLinkInbox.
 */
object DetailPickInbox {
    private var pending: String? = null

    fun offer(showId: String) {
        pending = showId
    }

    fun take(showId: String): Boolean {
        if (pending != showId) return false
        pending = null
        return true
    }
}
