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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicSessionsTest {
    private data class Player(val name: String, val state: Int, val song: Boolean = true)

    private fun choose(sessions: List<Player>, current: Player?) = chooseSession(
        sessions, current,
        same = { a, b -> a.name == b.name },
        active = { PlaybackStates.isActive(it.state) },
        hasSong = { it.song }
    )?.name

    private val chatgpt = Player("chatgpt", PlaybackState.STATE_STOPPED, song = false)
    private val videos = Player("videos", PlaybackState.STATE_PAUSED)

    @Test
    fun thePlayingAppIsFollowed() {
        val music = Player("music", PlaybackState.STATE_PLAYING)

        assertEquals("music", choose(listOf(chatgpt, videos, music), null))
    }

    @Test
    fun theFollowedAppIsKeptWhileItChangesSongs() {
        // Between two songs the player is neither playing nor first in the list
        val music = Player("music", PlaybackState.STATE_PAUSED)

        assertEquals("music", choose(listOf(videos, chatgpt, music), music))
    }

    @Test
    fun skippingCountsAsPlaying() {
        val music = Player("music", PlaybackState.STATE_SKIPPING_TO_NEXT)

        assertEquals("music", choose(listOf(videos, music), null))
    }

    @Test
    fun anotherAppThatStartsPlayingTakesOver() {
        val music = Player("music", PlaybackState.STATE_PAUSED)
        val podcast = Player("podcast", PlaybackState.STATE_PLAYING)

        assertEquals("podcast", choose(listOf(music, podcast), music))
    }

    @Test
    fun withoutAnythingPlayingAnAppWithASongComesFirst() {
        assertEquals("videos", choose(listOf(chatgpt, videos), null))
    }

    @Test
    fun nothingToFollow() {
        assertEquals(null, choose(emptyList(), null))
    }

    @Test
    fun aPlayerThatStopsAfterASkipIsToldToPlay() {
        val resume = SkipResume()

        resume.onSkip(wasPlaying = true, now = 0)

        assertFalse(resume.onState(PlaybackState.STATE_SKIPPING_TO_NEXT, now = 100))
        assertTrue(resume.onState(PlaybackState.STATE_PAUSED, now = 300))
        // Only once
        assertFalse(resume.onState(PlaybackState.STATE_PAUSED, now = 400))
    }

    @Test
    fun aPlayerThatKeepsPlayingIsLeftAlone() {
        val resume = SkipResume()

        resume.onSkip(wasPlaying = true, now = 0)

        assertFalse(resume.onState(PlaybackState.STATE_PLAYING, now = 200))
        assertFalse(resume.onState(PlaybackState.STATE_PAUSED, now = 1000))
    }

    @Test
    fun aSkipWhilePausedStaysPaused() {
        val resume = SkipResume()

        resume.onSkip(wasPlaying = false, now = 0)

        assertFalse(resume.onState(PlaybackState.STATE_PAUSED, now = 200))
    }

    @Test
    fun aPauseLongAfterTheSkipIsTheUsers() {
        val resume = SkipResume(windowMillis = 4000)

        resume.onSkip(wasPlaying = true, now = 0)

        assertFalse(resume.onState(PlaybackState.STATE_PAUSED, now = 5000))
    }
}
