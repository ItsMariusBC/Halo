/*
 * Copyright (C) 2026 Yutila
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

package com.stario.launcher.blocks.music

import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.util.Log
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.stario.launcher.activities.settings.dialogs.NotificationConfigurator
import com.stario.launcher.blocks.Block
import com.stario.launcher.blocks.HomeBlock
import com.stario.launcher.services.NotificationService
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.ui.common.grid.DynamicGridLayout
import com.stario.launcher.utils.Utils

/**
 * What is playing on the phone, with its controls, over a wave that moves with the music.
 *
 * The system only tells which apps are playing to an app with notification access, the
 * same access the notification dots use. Without it the block asks for it.
 */
class MusicBlock(activity: ThemedActivity) : HomeBlock(activity, Block.MUSIC) {
    private val sessions = activity.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(activity, NotificationService::class.java)
    private var controller: MediaController? = null

    private var state by mutableStateOf(MusicState())

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        follow(controllers.orEmpty())
    }

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(playback: PlaybackState?) = read()

        override fun onMetadataChanged(metadata: MediaMetadata?) = read()

        override fun onSessionDestroyed() = refresh()
    }

    // Access may have been given, or taken back, while the launcher was away
    private val resumeObserver = object : DefaultLifecycleObserver {
        override fun onResume(owner: LifecycleOwner) = refresh()
    }

    override val handlesTouches = true

    override fun layoutData(id: String) =
        DynamicGridLayout.ItemLayoutData(id, 0, 0, COLUMNS, 1).apply {
            minColSpan = MIN_COLUMNS
            maxRowSpan = 1
        }

    override fun createView(): View = ComposeView(activity).apply {
        setContent {
            StarioTheme(activity) {
                Music(
                    state = state,
                    opacity = backgroundOpacity,
                    onOpen = ::open,
                    onLongPress = { showMenu() },
                    onPrevious = { controller?.transportControls?.skipToPrevious() },
                    onPlayPause = ::playPause,
                    onNext = { controller?.transportControls?.skipToNext() }
                )
            }
        }
    }

    override fun onAttached() {
        activity.lifecycle.addObserver(resumeObserver)
        refresh()
    }

    override fun onDetached() {
        activity.lifecycle.removeObserver(resumeObserver)
        sessions.removeOnActiveSessionsChangedListener(sessionsListener)
        controller?.unregisterCallback(callback)
        controller = null
    }

    private fun refresh() {
        sessions.removeOnActiveSessionsChangedListener(sessionsListener)

        if (!Utils.isNotificationServiceEnabled(activity)) {
            state = MusicState(access = false)

            return
        }

        try {
            sessions.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
            follow(sessions.getActiveSessions(listenerComponent))
        } catch (exception: SecurityException) {
            Log.w(TAG, "Notification access was refused", exception)

            state = MusicState(access = false)
        }
    }

    // Follows the app that is playing, or else the first one that could
    private fun follow(controllers: List<MediaController>) {
        val chosen = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull()

        if (chosen?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = chosen
            chosen?.registerCallback(callback)
        }

        read()
    }

    private fun read() {
        val metadata = controller?.metadata

        state = MusicState(
            access = true,
            title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE),
            artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST),
            playing = controller?.playbackState?.state == PlaybackState.STATE_PLAYING
        )
    }

    private fun playPause() {
        val controls = controller?.transportControls ?: return

        if (state.playing) controls.pause() else controls.play()
    }

    // A tap opens the player, or the screen that gives the access the block needs
    private fun open() {
        if (!state.access) {
            NotificationConfigurator(activity).show()
        } else {
            controller?.sessionActivity?.send()
        }
    }

    private companion object {
        const val TAG = "MusicBlock"

        // A bar across the screen: it needs room for a title next to its three controls
        const val COLUMNS = 4
        const val MIN_COLUMNS = 3
    }
}

/**
 * @property access whether the launcher may know what is playing.
 * @property title null when nothing is playing.
 */
data class MusicState(
    val access: Boolean = true,
    val title: String? = null,
    val artist: String? = null,
    val playing: Boolean = false
)
