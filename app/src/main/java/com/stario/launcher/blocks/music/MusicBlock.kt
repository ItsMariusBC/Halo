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
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.util.Log
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.graphics.scale
import androidx.core.net.toUri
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
import java.io.IOException

/**
 * What is playing on the phone, with its controls. While music plays, the block shows the
 * background of iLoveMusic in the colours of the cover.
 *
 * The system only tells which apps are playing to an app with notification access, the
 * same access the notification dots use. Without it the block asks for it.
 */
class MusicBlock(activity: ThemedActivity) : HomeBlock(activity, Block.MUSIC) {
    private val sessions = activity.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(activity, NotificationService::class.java)
    private val skipResume = SkipResume()
    private var controller: MediaController? = null
    private var cover: Any? = null

    private var state by mutableStateOf(MusicState())
    private var colors by mutableStateOf(CoverPalette.DEFAULT)
    private var resumed by mutableStateOf(false)

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        follow(controllers.orEmpty())
    }

    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(playback: PlaybackState?) {
            if (playback != null && skipResume.onState(playback.state, SystemClock.uptimeMillis())) {
                controller?.transportControls?.play()
            }

            read()
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) = read()

        override fun onSessionDestroyed() = refresh()
    }

    private val lifecycleObserver = object : DefaultLifecycleObserver {
        // Access may have been given, or taken back, while the launcher was away
        override fun onResume(owner: LifecycleOwner) {
            resumed = true
            refresh()
        }

        // Nothing moves while the home screen is not shown
        override fun onPause(owner: LifecycleOwner) {
            resumed = false
        }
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
                    colors = colors,
                    animate = resumed,
                    opacity = backgroundOpacity,
                    onOpen = ::open,
                    onLongPress = { showMenu() },
                    onPrevious = { skip(next = false) },
                    onPlayPause = ::playPause,
                    onNext = { skip(next = true) }
                )
            }
        }
    }

    override fun onAttached() {
        activity.lifecycle.addObserver(lifecycleObserver)
        refresh()
    }

    override fun onDetached() {
        activity.lifecycle.removeObserver(lifecycleObserver)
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

    private fun follow(controllers: List<MediaController>) {
        val chosen = chooseSession(
            controllers, controller,
            same = { a, b -> a.sessionToken == b.sessionToken },
            active = { PlaybackStates.isActive(it.playbackState?.state) },
            hasSong = { it.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE) != null }
        )

        if (chosen?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = chosen
            chosen?.registerCallback(callback)
            skipResume.cancel()
        }

        read()
    }

    private fun read() {
        val metadata = controller?.metadata

        state = MusicState(
            access = true,
            title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE),
            artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST),
            playing = PlaybackStates.isActive(controller?.playbackState?.state)
        )

        readCover(metadata)
    }

    // The colours of the cover are worked out away from the main thread
    private fun readCover(metadata: MediaMetadata?) {
        val bitmap = metadata?.let {
            it.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: it.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: it.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        }
        val uri = metadata?.let {
            COVER_URIS.firstNotNullOfOrNull { key -> it.getString(key)?.takeIf(String::isNotBlank) }
        }
        val source: Any? = bitmap ?: uri

        if (source == cover) {
            return
        }
        cover = source

        if (source == null) {
            colors = CoverPalette.DEFAULT

            return
        }

        Utils.submitTask {
            val pixels = (bitmap ?: uri?.let(::load))?.let(::sample)
            val palette = pixels?.let(CoverPalette::fromPixels) ?: CoverPalette.DEFAULT

            activity.runOnUiThread {
                if (cover === source) {
                    colors = palette
                }
            }
        }
    }

    private fun load(uri: String): Bitmap? = try {
        activity.contentResolver.openInputStream(uri.toUri())?.use(BitmapFactory::decodeStream)
    } catch (exception: IOException) {
        Log.w(TAG, "Cannot read the cover", exception)
        null
    } catch (exception: SecurityException) {
        Log.w(TAG, "Cannot read the cover", exception)
        null
    }

    // The cover reduced as the site reduces it before reading its colours
    private fun sample(cover: Bitmap): IntArray {
        val readable = if (cover.config == Bitmap.Config.HARDWARE) {
            cover.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            cover
        }
        val size = CoverPalette.SAMPLE_SIZE
        val small = readable.scale(size, size)
        val pixels = IntArray(size * size)

        small.getPixels(pixels, 0, size, 0, 0, size, size)

        return pixels
    }

    private fun skip(next: Boolean) {
        val controls = controller?.transportControls ?: return

        skipResume.onSkip(state.playing, SystemClock.uptimeMillis())

        if (next) controls.skipToNext() else controls.skipToPrevious()
    }

    private fun playPause() {
        val controls = controller?.transportControls ?: return

        skipResume.cancel()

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

        val COVER_URIS = listOf(
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI,
            MediaMetadata.METADATA_KEY_ART_URI,
            MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI
        )

        // A bar across the screen: it needs room for a title next to its three controls
        const val COLUMNS = 4
        const val MIN_COLUMNS = 3
    }
}

/**
 * @property access whether the launcher may know what is playing.
 * @property title null when nothing is playing.
 * @property playing whether the player plays, or is on its way back to it.
 */
data class MusicState(
    val access: Boolean = true,
    val title: String? = null,
    val artist: String? = null,
    val playing: Boolean = false
)
