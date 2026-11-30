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

package com.clyse.halo.ui.common.clock

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.withSave
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// A web of light swaying under the surface, after the well-known tileable water caustic
private const val CAUSTICS_SHADER = """
uniform float scale;
uniform float time;
uniform float level;
uniform float depth;
uniform float strength;
layout(color) uniform half4 light;

half4 main(float2 p) {
    float2 q = mod(p / scale * 6.2831853, 6.2831853) - 250.0;
    float2 i = q;
    float c = 1.0;
    for (int n = 0; n < 4; n++) {
        float t = time * (1.0 - (3.5 / float(n + 1)));
        i = q + float2(cos(t - i.x) + sin(t + i.y), sin(t - i.y) + cos(t + i.x));
        c += 1.0 / length(float2(q.x / (sin(i.x + t) / 0.005), q.y / (cos(i.y + t) / 0.005)));
    }
    c = 1.17 - pow(c / 4.0, 1.4);
    float glow = clamp(pow(abs(c), 8.0), 0.0, 1.0);
    float fade = 1.0 - clamp((p.y - level) / depth, 0.0, 1.0);
    float k = glow * fade * strength;
    return half4(light.rgb * k, k);
}
"""

/**
 * Water that rises as the minute goes by. The whole surface is carried by the pull like a
 * weight on a spring, and along it runs a row of columns on springs: a sudden tilt or a shake
 * throws the water against one wall, and waves run across and bounce back before calming down.
 * It is lighter near the surface, darker deep down, edged with a glint, with light swaying in it.
 *
 * @param swell whether a gentle swell keeps rolling even when the phone is still.
 */
internal open class LiquidRenderer(private val swell: Boolean = false) : SecondsRenderer() {
    private val water = Slosh()
    private val surface = WaterSurface()
    private val random = Random(SEED)
    private val body = Path()
    private val edge = Path()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val light = Paint(Paint.ANTI_ALIAS_FLAG)
    private val depthMatrix = Matrix()
    private var depthColor = 0
    private var caustics: Any? = null
    private var lastFrame = 0L

    override fun draw(canvas: Canvas, frame: SecondsFrame) {
        val diagonal = hypot(frame.bounds.width(), frame.bounds.height())
        val radius = diagonal / 2
        val height = frame.bounds.height()

        drawPill(canvas, frame)

        val elapsed = (frame.uptimeMillis - lastFrame).coerceIn(0, MAX_FRAME_MILLIS)
        val seconds = if (lastFrame == 0L) 0f else elapsed / MILLIS
        lastFrame = frame.uptimeMillis

        val angle = water.follow(frame.feltAngle, seconds)
        stir(frame, angle, seconds)
        surface.step(seconds)

        val inset = inset(frame)
        val corner = frame.cornerRadius - inset
        var level = PillArea.levelFor(frame.filled, frame.bounds.width() - 2 * inset,
            frame.bounds.height() - 2 * inset, corner, angle)

        // Full: the surface goes above the pill, so the waves cannot open a gap at the top
        if (frame.filled >= 1f) {
            level -= height
        }
        // The waves grow from nothing over the first moments of the minute
        val calm = min(1f, frame.progress * FADE_IN)

        trace(frame, radius, level, height * calm)

        canvas.withSave {
            clipToInside(this, frame)
            translate(frame.bounds.centerX(), frame.bounds.centerY())
            rotate(angle)

            shade(frame.foreground.color, level, height)
            drawPath(body, fill)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                clipPath(body)
                drawCaustics(this, frame, level, height, radius)
            }

            glint.color = ColorUtils.blendARGB(frame.foreground.color, Color.WHITE, GLINT)
            glint.strokeWidth = height * GLINT_WIDTH
            drawPath(edge, glint)
        }
    }

    // The water lags behind a turn and is thrown about by a shake: both start waves
    private fun stir(frame: SecondsFrame, angle: Float, seconds: Float) {
        val lag = ((frame.feltAngle - angle) % FULL_TURN + FULL_TURN + HALF_TURN) % FULL_TURN - HALF_TURN

        // Pulled the other way the surface has not turned yet, the water piles up on that side
        surface.tilt(-lag * LAG_PUSH * seconds)

        val shake = hypot(frame.shakeX, frame.shakeY)
        if (shake > SPLASHING && seconds > 0f) {
            repeat(SPLASHES) {
                surface.push(random.nextInt(surface.columns), (random.nextFloat() - HALF) * shake * SPLASH * seconds)
            }
        }
    }

    // The surface: the springs, with a swell rolling over them for the waves
    private fun trace(frame: SecondsFrame, radius: Float, level: Float, waveHeight: Float) {
        val phase = (frame.uptimeMillis % SWELL_MILLIS) / SWELL_MILLIS.toFloat() * TURN
        val wavelength = frame.bounds.width() * WAVELENGTH
        val steps = surface.columns * DETAIL

        body.rewind()
        edge.rewind()

        for (i in 0..steps) {
            val share = i / steps.toFloat()
            val x = -radius + 2 * radius * share
            var y = level - surface.heightAt(share) * waveHeight

            if (swell) {
                y += waveHeight * SWELL_HEIGHT * sin(x / wavelength * TURN + phase)
            }

            if (i == 0) {
                body.moveTo(x, y)
                edge.moveTo(x, y)
            } else {
                body.lineTo(x, y)
                edge.lineTo(x, y)
            }
        }

        body.lineTo(radius, radius + OVERDRAW)
        body.lineTo(-radius, radius + OVERDRAW)
        body.close()
    }

    // Lighter at the surface, darker deep down
    private fun shade(color: Int, level: Float, height: Float) {
        if (color != depthColor || fill.shader == null) {
            fill.shader = LinearGradient(
                0f, 0f, 0f, 1f,
                ColorUtils.blendARGB(color, Color.WHITE, SHALLOW),
                ColorUtils.blendARGB(color, Color.BLACK, DEEP),
                Shader.TileMode.CLAMP
            )
            depthColor = color
        }

        depthMatrix.setScale(1f, height * DEPTH)
        depthMatrix.postTranslate(0f, level)
        fill.shader.setLocalMatrix(depthMatrix)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawCaustics(canvas: Canvas, frame: SecondsFrame, level: Float, height: Float, radius: Float) {
        val shader = (caustics as? RuntimeShader) ?: RuntimeShader(CAUSTICS_SHADER).also {
            caustics = it
            light.shader = it
        }

        shader.setFloatUniform("scale", height * CAUSTIC_SCALE)
        shader.setFloatUniform("time", frame.uptimeMillis / MILLIS * CAUSTIC_SPEED)
        shader.setFloatUniform("level", level)
        shader.setFloatUniform("depth", height * CAUSTIC_DEPTH)
        shader.setFloatUniform("strength", CAUSTIC_STRENGTH)
        shader.setColorUniform("light", ColorUtils.blendARGB(frame.foreground.color, Color.WHITE, CAUSTIC_LIGHT))

        canvas.drawRect(-radius, level - height, radius, radius + OVERDRAW, light)
    }

    private companion object {
        const val OVERDRAW = 100f
        const val MILLIS = 1000f
        const val MAX_FRAME_MILLIS = 100L
        const val SEED = 3L
        const val TURN = (2 * Math.PI).toFloat()
        const val FULL_TURN = 360f
        const val HALF_TURN = 180f
        const val HALF = 0.5f
        const val FADE_IN = 20f

        // Points drawn between two columns
        const val DETAIL = 2

        // How hard a lag of one degree, kept a second, throws the water against a wall
        const val LAG_PUSH = 0.05f

        // Above this shake (in gravities) the surface gets choppy, the more so the harder
        const val SPLASHING = 0.25f
        const val SPLASHES = 3
        const val SPLASH = 6f

        // The swell of the waves, in shares of the height and width of the pill
        const val SWELL_HEIGHT = 0.03f
        const val WAVELENGTH = 0.8f
        const val SWELL_MILLIS = 2400L

        // Colors, as shares of white or black mixed into the color of the water
        const val SHALLOW = 0.16f
        const val DEEP = 0.45f
        const val DEPTH = 0.9f
        const val GLINT = 0.55f
        const val GLINT_WIDTH = 0.022f

        const val CAUSTIC_SCALE = 0.45f
        const val CAUSTIC_SPEED = 0.6f
        const val CAUSTIC_DEPTH = 0.7f
        const val CAUSTIC_STRENGTH = 0.65f
        const val CAUSTIC_LIGHT = 0.6f
    }
}

/** The water with a swell that keeps rolling. */
internal class WaveRenderer : LiquidRenderer(swell = true)
