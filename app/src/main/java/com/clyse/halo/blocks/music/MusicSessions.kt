/*
 * Copyright (C) 2026 Halo contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */

package com.clyse.halo.blocks.music

import android.media.session.PlaybackState

/** The states of a player that count as playing: it is playing, or on its way back to it. */
internal object PlaybackStates {
    private val ACTIVE = setOf(
        PlaybackState.STATE_PLAYING,
        PlaybackState.STATE_BUFFERING,
        PlaybackState.STATE_CONNECTING,
        PlaybackState.STATE_FAST_FORWARDING,
        PlaybackState.STATE_REWINDING,
        PlaybackState.STATE_SKIPPING_TO_NEXT,
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM
    )

    fun isActive(state: Int?): Boolean = state in ACTIVE
}

/**
 * Picks the player the block follows among those the system lists.
 *
 * The one followed so far is kept while it plays, and also while nothing else plays: a player
 * goes through other states while it changes songs, and the controls must not move to
 * another app meanwhile.
 *
 * @param same whether two entries are the same player.
 * @param active whether a player is playing.
 * @param hasSong whether a player has a song to show.
 */
internal fun <T> chooseSession(
    sessions: List<T>,
    current: T?,
    same: (T, T) -> Boolean,
    active: (T) -> Boolean,
    hasSong: (T) -> Boolean
): T? {
    val followed = current?.let { kept -> sessions.firstOrNull { same(it, kept) } }

    return when {
        followed != null && active(followed) -> followed
        else -> sessions.firstOrNull(active)
            ?: followed
            ?: sessions.firstOrNull(hasSong)
            ?: sessions.firstOrNull()
    }
}

/**
 * Some players stop when they are told to change songs from outside. After a skip on a
 * player that was playing, this says when to ask it to play again.
 */
internal class SkipResume(private val windowMillis: Long = WINDOW_MILLIS) {
    private var until = 0L

    /** A skip was sent; [wasPlaying] tells whether the player was playing before it. */
    fun onSkip(wasPlaying: Boolean, now: Long) {
        until = if (wasPlaying) now + windowMillis else 0L
    }

    /** The user paused or played on purpose: their choice stands. */
    fun cancel() {
        until = 0L
    }

    /** @return whether the player has to be asked to play again. */
    fun onState(state: Int, now: Long): Boolean {
        if (now > until) {
            return false
        }

        return when (state) {
            PlaybackState.STATE_PLAYING -> {
                until = 0L
                false
            }

            PlaybackState.STATE_PAUSED, PlaybackState.STATE_STOPPED -> {
                until = 0L
                true
            }

            else -> false
        }
    }

    private companion object {
        // Long enough for a player to load the next song
        const val WINDOW_MILLIS = 4000L
    }
}
