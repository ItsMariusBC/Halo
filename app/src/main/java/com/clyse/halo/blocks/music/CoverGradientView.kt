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

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.Matrix
import android.os.SystemClock
import android.util.Log
import android.view.TextureView
import androidx.annotation.RawRes
import com.clyse.halo.R
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * The background of iLoveMusic: a large plane bent by noise, seen in perspective, coloured
 * with three colours and turned into a grain of coloured dots.
 *
 * Same geometry, camera, uniforms and passes as the site. A block is far wider than a
 * screen, so the scene is framed as the site frames it in a 16:9 window as wide as the view,
 * and the view shows the band across its middle. Like the site, which renders at one pixel
 * per CSS pixel, it renders at one pixel per dp and lets the view scale the picture up.
 */
@SuppressLint("ViewConstructor")
class CoverGradientView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {
    private val lock = Object()
    private var thread: RenderThread? = null

    // Read by the render thread under the lock
    private var running = false
    private var targetColors = CoverPalette.DEFAULT.copyOf()
    private var colorsChangedAt = 0L

    init {
        surfaceTextureListener = this
        isOpaque = true
    }

    /** Whether the picture moves. Nothing is drawn while it is off. */
    fun setRunning(value: Boolean) = synchronized(lock) {
        running = value
        lock.notifyAll()
    }

    /** The colours to move to, over [TRANSITION_MILLIS], as three RGB values. */
    fun setColors(colors: IntArray) = synchronized(lock) {
        if (!colors.contentEquals(targetColors)) {
            targetColors = colors.copyOf()
            colorsChangedAt = SystemClock.uptimeMillis()
        }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        thread = RenderThread(surface).also {
            it.resize(width, height)
            it.start()
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        thread?.resize(width, height)
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        thread?.let {
            it.finish()
            it.join()
        }
        thread = null

        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private inner class RenderThread(private val surface: SurfaceTexture) : Thread("CoverGradient") {
        private var finished = false
        private var sizeChanged = false
        private var viewWidth = 0
        private var viewHeight = 0

        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var config: EGLConfig? = null

        private var width = 1
        private var height = 1
        private var sceneProgram = 0
        private var grainProgram = 0
        private var planeVertices = 0
        private var planeIndices = 0
        private var quad = 0
        private var frameBuffer = 0
        private var frameTexture = 0
        private var depthBuffer = 0

        private val projection = FloatArray(MATRIX)
        private val view = FloatArray(MATRIX)
        private val model = FloatArray(MATRIX)
        private val mvp = FloatArray(MATRIX)
        private val scratch = FloatArray(MATRIX)

        // Colours as the site moves them: from where they were towards the target
        private val fromColors = FloatArray(COLOR_FLOATS)
        private val currentColors = FloatArray(COLOR_FLOATS)
        private var shownTarget = IntArray(0)

        private var time = 0f
        private val surfaceSize = IntArray(1)

        fun resize(width: Int, height: Int) = synchronized(lock) {
            viewWidth = width
            viewHeight = height
            sizeChanged = true
        }

        fun finish() = synchronized(lock) {
            finished = true
            lock.notifyAll()
        }

        override fun run() {
            try {
                if (!setUp()) {
                    return
                }

                var last = SystemClock.uptimeMillis()

                while (true) {
                    val target: IntArray
                    val changedAt: Long

                    synchronized(lock) {
                        while (!finished && !running) {
                            lock.wait()
                            last = SystemClock.uptimeMillis()
                        }

                        if (finished) {
                            return
                        }

                        if (sizeChanged) {
                            applySize()
                            sizeChanged = false
                        }

                        target = targetColors
                        changedAt = colorsChangedAt
                    }

                    val now = SystemClock.uptimeMillis()
                    time += (now - last) / MILLIS
                    last = now

                    updateColors(target, changedAt, now)
                    drawFrame()
                    EGL14.eglSwapBuffers(display, eglSurface)

                    if (sizeDrifted()) {
                        synchronized(lock) { sizeChanged = true }
                    }

                    val spent = SystemClock.uptimeMillis() - now
                    sleep(max(0L, FRAME_MILLIS - spent))
                }
            } catch (exception: InterruptedException) {
                Log.w(TAG, "Render thread interrupted", exception)
            } finally {
                tearDown()
            }
        }

        private fun setUp(): Boolean {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val version = IntArray(2)
            EGL14.eglInitialize(display, version, 0, version, 1)

            val configs = arrayOfNulls<EGLConfig>(1)
            val count = IntArray(1)
            EGL14.eglChooseConfig(
                display,
                intArrayOf(
                    EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                    EGL14.EGL_RED_SIZE, CHANNEL_BITS, EGL14.EGL_GREEN_SIZE, CHANNEL_BITS,
                    EGL14.EGL_BLUE_SIZE, CHANNEL_BITS, EGL14.EGL_ALPHA_SIZE, CHANNEL_BITS,
                    EGL14.EGL_NONE
                ),
                0, configs, 0, 1, count, 0
            )
            config = configs[0]
            if (count[0] == 0 || config == null) {
                Log.e(TAG, "No EGL configuration")

                return false
            }

            context = EGL14.eglCreateContext(
                display, config, EGL14.EGL_NO_CONTEXT,
                intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0
            )

            synchronized(lock) {
                applyBufferSize()
                sizeChanged = false
            }
            createWindowSurface()

            sceneProgram = program(R.raw.cover_gradient_vert, R.raw.cover_gradient_frag)
            grainProgram = program(R.raw.cover_halftone_vert, R.raw.cover_halftone_frag)
            createPlane()
            createQuad()
            createFrameBuffer()
            setUpCamera()

            synchronized(lock) {
                shownTarget = targetColors
                for (i in 0 until COLORS) {
                    CoverPalette.mix(shownTarget[i], shownTarget[i], 1f, currentColors, i * CHANNELS)
                }
            }

            return true
        }

        private fun createWindowSurface() {
            eglSurface = EGL14.eglCreateWindowSurface(
                display, config, surface, intArrayOf(EGL14.EGL_NONE), 0
            )
            EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)

            // Drawn at the size the surface really has, should it differ from the one asked
            val size = IntArray(1)
            EGL14.eglQuerySurface(display, eglSurface, EGL14.EGL_WIDTH, size, 0)
            val actualWidth = size[0]
            EGL14.eglQuerySurface(display, eglSurface, EGL14.EGL_HEIGHT, size, 0)
            val actualHeight = size[0]

            val known = actualWidth > 0 && actualHeight > 0

            if (known && (actualWidth != width || actualHeight != height)) {
                Log.w(TAG, "Surface of ${actualWidth}x$actualHeight instead of ${width}x$height")

                width = actualWidth
                height = actualHeight
            }
        }

        /**
         * Whether the surface no longer has the size it is drawn at. The TextureView sets the
         * buffers back to its own size in pixels when it makes its layer again, as when the
         * home screen comes back, and does not say so.
         */
        private fun sizeDrifted(): Boolean {
            EGL14.eglQuerySurface(display, eglSurface, EGL14.EGL_WIDTH, surfaceSize, 0)
            val actualWidth = surfaceSize[0]
            EGL14.eglQuerySurface(display, eglSurface, EGL14.EGL_HEIGHT, surfaceSize, 0)
            val actualHeight = surfaceSize[0]
            val drifted = actualWidth > 0 && actualHeight > 0 && (actualWidth != width || actualHeight != height)

            if (drifted) {
                Log.w(TAG, "Surface drifted to ${actualWidth}x$actualHeight from ${width}x$height")
            }

            return drifted
        }

        // One pixel per dp, as the site renders one pixel per CSS pixel
        private fun applyBufferSize() {
            val density = resources.displayMetrics.density

            width = max(1, (viewWidth / density).roundToInt())
            height = max(1, (viewHeight / density).roundToInt())
            surface.setDefaultBufferSize(width, height)
        }

        private fun applySize() {
            applyBufferSize()

            // The surface keeps the size it had when it was made: make it again
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, context)
            EGL14.eglDestroySurface(display, eglSurface)
            createWindowSurface()

            GLES20.glDeleteFramebuffers(1, intArrayOf(frameBuffer), 0)
            GLES20.glDeleteTextures(1, intArrayOf(frameTexture), 0)
            GLES20.glDeleteRenderbuffers(1, intArrayOf(depthBuffer), 0)
            createFrameBuffer()
            setUpCamera()
        }

        private fun updateColors(target: IntArray, changedAt: Long, now: Long) {
            if (target !== shownTarget) {
                fromColors.indices.forEach { fromColors[it] = currentColors[it] }
                shownTarget = target
            }

            val t = ((now - changedAt) / TRANSITION_MILLIS.toFloat()).coerceIn(0f, 1f)
            // The ease in and out of the site
            val eased = if (t < HALF) 2 * t * t else 1 - (2 - 2 * t).let { it * it } / 2

            for (i in 0 until COLOR_FLOATS) {
                val shift = (CHANNELS - 1 - i % CHANNELS) * BYTE_BITS
                val to = (target[i / CHANNELS] shr shift and BYTE) / BYTE.toFloat()

                currentColors[i] = fromColors[i] + (to - fromColors[i]) * eased
            }
        }

        private fun drawFrame() {
            // The scene, into a texture
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, frameBuffer)
            GLES20.glViewport(0, 0, width, height)
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            GLES20.glEnable(GLES20.GL_DEPTH_TEST)
            GLES20.glDepthFunc(GLES20.GL_LEQUAL)
            GLES20.glDisable(GLES20.GL_CULL_FACE)

            GLES20.glUseProgram(sceneProgram)
            GLES20.glUniformMatrix4fv(uniform(sceneProgram, "uMvp"), 1, false, mvp, 0)
            GLES20.glUniform1f(uniform(sceneProgram, "uTime"), time)
            GLES20.glUniform1f(uniform(sceneProgram, "uSpeed"), SPEED)
            GLES20.glUniform1f(uniform(sceneProgram, "uLoadingTime"), 1f)
            GLES20.glUniform1f(uniform(sceneProgram, "uNoiseDensity"), NOISE_DENSITY)
            GLES20.glUniform1f(uniform(sceneProgram, "uNoiseStrength"), NOISE_STRENGTH)
            GLES20.glUniform1f(uniform(sceneProgram, "uLight"), LIGHT)
            GLES20.glUniform3fv(uniform(sceneProgram, "uColor1"), 1, currentColors, 0)
            GLES20.glUniform3fv(uniform(sceneProgram, "uColor2"), 1, currentColors, CHANNELS)
            GLES20.glUniform3fv(uniform(sceneProgram, "uColor3"), 1, currentColors, 2 * CHANNELS)

            val position = GLES20.glGetAttribLocation(sceneProgram, "aPosition")
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, planeVertices)
            GLES20.glEnableVertexAttribArray(position)
            GLES20.glVertexAttribPointer(position, POSITION_SIZE, GLES20.GL_FLOAT, false, 0, 0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, planeIndices)
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, INDEX_COUNT, GLES20.GL_UNSIGNED_SHORT, 0)
            GLES20.glDisableVertexAttribArray(position)

            // The grain, onto the screen
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            GLES20.glViewport(0, 0, width, height)
            GLES20.glDisable(GLES20.GL_DEPTH_TEST)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)

            GLES20.glUseProgram(grainProgram)
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, frameTexture)
            GLES20.glUniform1i(uniform(grainProgram, "tDiffuse"), 0)
            GLES20.glUniform1i(uniform(grainProgram, "shape"), 1)
            GLES20.glUniform1f(uniform(grainProgram, "radius"), GRAIN_RADIUS)
            GLES20.glUniform1f(uniform(grainProgram, "rotateR"), GRAIN_ROTATION)
            GLES20.glUniform1f(uniform(grainProgram, "rotateG"), GRAIN_ROTATION * GREEN_GRID)
            GLES20.glUniform1f(uniform(grainProgram, "rotateB"), GRAIN_ROTATION * BLUE_GRID)
            GLES20.glUniform1f(uniform(grainProgram, "scatter"), 1f)
            GLES20.glUniform1f(uniform(grainProgram, "width"), width.toFloat())
            GLES20.glUniform1f(uniform(grainProgram, "height"), height.toFloat())
            GLES20.glUniform1f(uniform(grainProgram, "blending"), GRAIN_AMOUNT)
            GLES20.glUniform1i(uniform(grainProgram, "blendingMode"), 1)
            GLES20.glUniform1i(uniform(grainProgram, "greyscale"), 0)
            GLES20.glUniform1i(uniform(grainProgram, "disable"), 0)

            val quadPosition = GLES20.glGetAttribLocation(grainProgram, "position")
            val quadUv = GLES20.glGetAttribLocation(grainProgram, "uv")
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, quad)
            GLES20.glEnableVertexAttribArray(quadPosition)
            GLES20.glEnableVertexAttribArray(quadUv)
            GLES20.glVertexAttribPointer(quadPosition, POSITION_SIZE, GLES20.GL_FLOAT, false, QUAD_STRIDE, 0)
            GLES20.glVertexAttribPointer(quadUv, UV_SIZE, GLES20.GL_FLOAT, false, QUAD_STRIDE, UV_OFFSET)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, QUAD_VERTICES)
            GLES20.glDisableVertexAttribArray(quadPosition)
            GLES20.glDisableVertexAttribArray(quadUv)
        }

        // planeGeometry args={[10, 10, 192, 192]} of three.js, same vertex order
        private fun createPlane() {
            val vertices = FloatArray(GRID_POINTS * GRID_POINTS * POSITION_SIZE)
            var v = 0
            for (iy in 0 until GRID_POINTS) {
                for (ix in 0 until GRID_POINTS) {
                    vertices[v++] = ix * PLANE_SIZE / SEGMENTS - PLANE_SIZE / 2
                    vertices[v++] = -(iy * PLANE_SIZE / SEGMENTS - PLANE_SIZE / 2)
                    vertices[v++] = 0f
                }
            }

            val indices = ShortArray(INDEX_COUNT)
            var i = 0
            for (iy in 0 until SEGMENTS) {
                for (ix in 0 until SEGMENTS) {
                    val a = ix + GRID_POINTS * iy
                    val b = ix + GRID_POINTS * (iy + 1)
                    val c = ix + 1 + GRID_POINTS * (iy + 1)
                    val d = ix + 1 + GRID_POINTS * iy

                    for (index in intArrayOf(a, b, d, b, c, d)) {
                        indices[i++] = index.toShort()
                    }
                }
            }

            planeVertices = buffer(GLES20.GL_ARRAY_BUFFER, floats(vertices), vertices.size * FLOAT_BYTES)
            planeIndices = buffer(
                GLES20.GL_ELEMENT_ARRAY_BUFFER,
                ByteBuffer.allocateDirect(indices.size * SHORT_BYTES).order(ByteOrder.nativeOrder())
                    .asShortBuffer().put(indices).position(0),
                indices.size * SHORT_BYTES
            )
        }

        private fun createQuad() {
            val data = floatArrayOf(
                -1f, -1f, 0f, 0f, 0f,
                1f, -1f, 0f, 1f, 0f,
                -1f, 1f, 0f, 0f, 1f,
                1f, 1f, 0f, 1f, 1f
            )

            quad = buffer(GLES20.GL_ARRAY_BUFFER, floats(data), data.size * FLOAT_BYTES)
        }

        private fun createFrameBuffer() {
            val ids = IntArray(1)

            GLES20.glGenTextures(1, ids, 0)
            frameTexture = ids[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, frameTexture)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
                GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null
            )
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            GLES20.glGenRenderbuffers(1, ids, 0)
            depthBuffer = ids[0]
            GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, depthBuffer)
            GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, width, height)

            GLES20.glGenFramebuffers(1, ids, 0)
            frameBuffer = ids[0]
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, frameBuffer)
            GLES20.glFramebufferTexture2D(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, frameTexture, 0
            )
            GLES20.glFramebufferRenderbuffer(
                GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, depthBuffer
            )
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        }

        // Camera and mesh placed as on the site
        private fun setUpCamera() {
            // The 16:9 frame of the site, or the view itself when it is taller than that
            val frameHeight = max(height.toFloat(), width * FRAME_HEIGHT / FRAME_WIDTH)
            val halfHeight = NEAR * tan(Math.toRadians(FIELD_OF_VIEW / 2.0)).toFloat()
            val halfWidth = halfHeight * width / frameHeight
            val bandHalfHeight = halfHeight * height / frameHeight

            Matrix.frustumM(projection, 0, -halfWidth, halfWidth, -bandHalfHeight, bandHalfHeight, NEAR, FAR)

            val polar = CAMERA_POLAR_DEGREES * PI / HALF_TURN
            val azimuth = PI
            Matrix.setLookAtM(
                view, 0,
                (CAMERA_DISTANCE * sin(polar) * sin(azimuth)).toFloat(),
                (CAMERA_DISTANCE * cos(polar)).toFloat(),
                (CAMERA_DISTANCE * sin(polar) * cos(azimuth)).toFloat(),
                0f, 0f, 0f,
                0f, 1f, 0f
            )

            // Euler angles in radians, in the XYZ order three.js uses by default
            Matrix.setIdentityM(model, 0)
            Matrix.rotateM(model, 0, Math.toDegrees(MESH_ROTATION_X).toFloat(), 1f, 0f, 0f)
            Matrix.rotateM(model, 0, Math.toDegrees(MESH_ROTATION_Z).toFloat(), 0f, 0f, 1f)

            Matrix.multiplyMM(scratch, 0, view, 0, model, 0)
            Matrix.multiplyMM(mvp, 0, projection, 0, scratch, 0)
        }

        private fun program(@RawRes vertex: Int, @RawRes fragment: Int): Int {
            val program = GLES20.glCreateProgram()

            GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, vertex))
            GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, fragment))
            GLES20.glLinkProgram(program)

            val linked = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0)
            if (linked[0] == 0) {
                Log.e(TAG, "Program not linked: " + GLES20.glGetProgramInfoLog(program))
            }

            return program
        }

        private fun shader(type: Int, @RawRes source: Int): Int {
            val shader = GLES20.glCreateShader(type)
            val code = resources.openRawResource(source).bufferedReader().use { it.readText() }

            GLES20.glShaderSource(shader, code)
            GLES20.glCompileShader(shader)

            val compiled = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
            if (compiled[0] == 0) {
                Log.e(TAG, "Shader not compiled: " + GLES20.glGetShaderInfoLog(shader))
            }

            return shader
        }

        private fun buffer(target: Int, data: java.nio.Buffer, bytes: Int): Int {
            val ids = IntArray(1)

            GLES20.glGenBuffers(1, ids, 0)
            GLES20.glBindBuffer(target, ids[0])
            GLES20.glBufferData(target, bytes, data, GLES20.GL_STATIC_DRAW)
            GLES20.glBindBuffer(target, 0)

            return ids[0]
        }

        private fun floats(values: FloatArray) =
            ByteBuffer.allocateDirect(values.size * FLOAT_BYTES).order(ByteOrder.nativeOrder())
                .asFloatBuffer().put(values).position(0)

        private fun uniform(program: Int, name: String) = GLES20.glGetUniformLocation(program, name)

        private fun tearDown() {
            if (display == EGL14.EGL_NO_DISPLAY) {
                return
            }

            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, eglSurface)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglTerminate(display)
        }
    }

    private companion object {
        const val TAG = "CoverGradientView"

        /** Time the colours take to move to those of a new song, as on the site. */
        const val TRANSITION_MILLIS = 1000L

        // The site draws 30 frames per second: the picture moves slowly
        const val FRAME_MILLIS = 1000L / 30
        const val MILLIS = 1000f

        // Uniforms of the site
        const val SPEED = 0.3f
        const val NOISE_DENSITY = 1.5f
        const val NOISE_STRENGTH = 1.7f
        const val LIGHT = 1.2f * 0.8f
        const val GRAIN_RADIUS = 2f

        // Share of the picture made of the dots of the grain, the rest staying smooth. The site
        // keeps none of the smooth picture, which is too much grain on a block this small
        const val GRAIN_AMOUNT = 0.8f
        const val GRAIN_ROTATION = (PI / 12).toFloat()
        const val GREEN_GRID = 2
        const val BLUE_GRID = 3

        // Camera of the site
        const val FIELD_OF_VIEW = 45f
        const val NEAR = 0.1f
        const val FAR = 1000f
        const val FRAME_WIDTH = 16f
        const val FRAME_HEIGHT = 9f
        const val CAMERA_DISTANCE = 2.8
        const val CAMERA_POLAR_DEGREES = 80.0
        const val HALF_TURN = 180.0

        // Mesh of the site: rotation={[50, 0, -60]}, planeGeometry args={[10, 10, 192, 192]}
        const val MESH_ROTATION_X = 50.0
        const val MESH_ROTATION_Z = -60.0
        const val PLANE_SIZE = 10f
        const val SEGMENTS = 192
        const val GRID_POINTS = SEGMENTS + 1
        const val INDEX_COUNT = SEGMENTS * SEGMENTS * 6

        const val COLORS = 3
        const val CHANNELS = 3
        const val COLOR_FLOATS = COLORS * CHANNELS
        const val BYTE = 0xFF
        const val BYTE_BITS = 8
        const val HALF = 0.5f
        const val CHANNEL_BITS = 8
        const val MATRIX = 16
        const val POSITION_SIZE = 3
        const val UV_SIZE = 2
        const val FLOAT_BYTES = 4
        const val SHORT_BYTES = 2
        const val QUAD_VERTICES = 4
        const val QUAD_STRIDE = (POSITION_SIZE + UV_SIZE) * FLOAT_BYTES
        const val UV_OFFSET = POSITION_SIZE * FLOAT_BYTES
    }
}
