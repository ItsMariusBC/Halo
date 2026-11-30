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

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * The three colours of the background of a song, taken from its cover.
 *
 * Port of `lib/palette.ts` from iLoveMusic, kept step for step so a cover gives the same
 * colours as on the site: the most present saturated mid-tone, a second colour that stands
 * apart from it, and a very dark version of the first. Brightness is capped so light text
 * stays readable on top.
 */
object CoverPalette {
    /** Colours used when there is no cover, those of the site. */
    val DEFAULT = intArrayOf(DEFAULT_ACCENT, DEFAULT_PRIMARY, DEFAULT_DARK)

    /** Side of the square the cover is reduced to before its pixels are read. */
    const val SAMPLE_SIZE = 48

    // The shader lights the scene, so colours end up brighter than specified
    private const val MAX_LUMINANCE_PRIMARY = 0.14
    private const val MAX_LUMINANCE_ACCENT = 0.2

    private const val OPAQUE_ENOUGH = 128
    private const val CHANNEL = 255.0
    private const val SATURATION_FLOOR = 0.15
    private const val MID_TONE_FALLOFF = 1.2
    private const val HUE_GAP = 35.0
    private const val LIGHTNESS_GAP = 0.25
    private const val HUE_SHIFT = 30.0
    private const val DARK_SATURATION = 0.5
    private const val DARK_LIGHTNESS = 0.09
    private const val GREY = 0.08
    private const val MIN_SATURATION = 0.3
    private const val LIGHTNESS_STEP = 0.02

    private data class Hsl(val h: Double, val s: Double, val l: Double)

    private class Bucket {
        var r = 0.0
        var g = 0.0
        var b = 0.0
        var weight = 0.0
    }

    /**
     * @param pixels the cover in ARGB, as `Bitmap.getPixels` gives it.
     * @return three colours in RGB, without alpha.
     */
    fun fromPixels(pixels: IntArray): IntArray {
        // Insertion order is kept so equal weights rank as on the site
        val buckets = LinkedHashMap<Int, Bucket>()

        for (pixel in pixels) {
            val r = pixel shr RED_SHIFT and BYTE
            val g = pixel shr GREEN_SHIFT and BYTE
            val b = pixel and BYTE
            val hsl = rgbToHsl(r.toDouble(), g.toDouble(), b.toDouble())

            // Favour saturated mid-tones: near-black and near-white pixels say little
            val weight = (SATURATION_FLOOR + hsl.s) * (1 - abs(hsl.l - HALF) * MID_TONE_FALLOFF)

            // Too transparent pixels do not count
            if (pixel ushr ALPHA_SHIFT < OPAQUE_ENOUGH || weight <= 0) {
                continue
            }

            val key = (r shr NIBBLE shl BYTE_BITS) or (g shr NIBBLE shl NIBBLE) or (b shr NIBBLE)
            val bucket = buckets.getOrPut(key, ::Bucket)
            bucket.r += r * weight
            bucket.g += g * weight
            bucket.b += b * weight
            bucket.weight += weight
        }

        val ranked = buckets.values
            .sortedByDescending { it.weight }
            .map { rgbToHsl(it.r / it.weight, it.g / it.weight, it.b / it.weight) }

        if (ranked.isEmpty()) {
            return DEFAULT.copyOf()
        }

        val primary = ranked[0]
        val accent = ranked.firstOrNull {
            hueDistance(it.h, primary.h) > HUE_GAP || abs(it.l - primary.l) > LIGHTNESS_GAP
        } ?: primary.copy(h = (primary.h + HUE_SHIFT) % FULL_TURN)

        return intArrayOf(
            hslToRgb(tune(accent, ACCENT_MIN_L, ACCENT_MAX_L, MAX_LUMINANCE_ACCENT)),
            hslToRgb(tune(primary, PRIMARY_MIN_L, PRIMARY_MAX_L, MAX_LUMINANCE_PRIMARY)),
            hslToRgb(primary.copy(s = min(primary.s, DARK_SATURATION), l = DARK_LIGHTNESS))
        )
    }

    /** Keeps a colour readable behind light text: clamps lightness, floors saturation, caps luminance. */
    private fun tune(color: Hsl, minL: Double, maxL: Double, maxLuminance: Double): Hsl {
        val grayscale = color.s < GREY
        var tuned = Hsl(
            color.h,
            if (grayscale) color.s else max(color.s, MIN_SATURATION),
            max(minL, min(maxL, color.l))
        )

        while (tuned.l > GREY && relativeLuminance(hslToRgb(tuned)) > maxLuminance) {
            tuned = tuned.copy(l = tuned.l - LIGHTNESS_STEP)
        }

        return tuned
    }

    /** Relative luminance of an RGB colour, as WCAG defines it. */
    fun relativeLuminance(rgb: Int): Double {
        fun channel(value: Int): Double {
            val c = value / CHANNEL

            return if (c <= LINEAR_LIMIT) c / LINEAR_SLOPE else ((c + GAMMA_OFFSET) / (1 + GAMMA_OFFSET)).pow(GAMMA)
        }

        return LUMA_R * channel(rgb shr RED_SHIFT and BYTE) +
                LUMA_G * channel(rgb shr GREEN_SHIFT and BYTE) +
                LUMA_B * channel(rgb and BYTE)
    }

    /** Linear blend of two RGB colours, [t] from 0 to 1, without rounding. */
    fun mix(from: Int, to: Int, t: Float, into: FloatArray, offset: Int) {
        for (channel in 0 until CHANNELS) {
            val shift = (CHANNELS - 1 - channel) * BYTE_BITS
            val a = from shr shift and BYTE
            val b = to shr shift and BYTE

            into[offset + channel] = (a + (b - a) * t) / CHANNEL.toFloat()
        }
    }

    private fun hueDistance(a: Double, b: Double): Double {
        val d = abs(a - b) % FULL_TURN

        return if (d > HALF_TURN) FULL_TURN - d else d
    }

    private fun rgbToHsl(r: Double, g: Double, b: Double): Hsl {
        val rn = r / CHANNEL
        val gn = g / CHANNEL
        val bn = b / CHANNEL
        val max = max(rn, max(gn, bn))
        val min = min(rn, min(gn, bn))
        val l = (max + min) / 2
        val d = max - min

        if (d == 0.0) {
            return Hsl(0.0, 0.0, l)
        }

        val s = if (l > HALF) d / (2 - max - min) else d / (max + min)
        val h = when (max) {
            rn -> ((gn - bn) / d + if (gn < bn) SECTORS else 0.0) * SECTOR
            gn -> ((bn - rn) / d + GREEN_SECTOR) * SECTOR
            else -> ((rn - gn) / d + BLUE_SECTOR) * SECTOR
        }

        return Hsl(h, s, l)
    }

    private fun hslToRgb(color: Hsl): Int {
        val a = color.s * min(color.l, 1 - color.l)

        fun f(n: Int): Int {
            val k = (n + color.h / HUE_PER_HOUR) % HOURS
            val value = color.l - a * max(-1.0, min(k - RISE_END, min(FALL_START - k, 1.0)))

            // Math.round rounds halves up, as JavaScript does
            return Math.round(value * CHANNEL).toInt()
        }

        return (f(RED_HOUR) shl RED_SHIFT) or (f(GREEN_HOUR) shl GREEN_SHIFT) or f(BLUE_HOUR)
    }

    private const val HALF = 0.5
    private const val FULL_TURN = 360.0
    private const val HALF_TURN = 180.0
    private const val SECTOR = 60.0
    private const val SECTORS = 6.0
    private const val HOURS = 12.0
    private const val HUE_PER_HOUR = 30.0
    private const val GREEN_SECTOR = 2.0
    private const val BLUE_SECTOR = 4.0

    // The CSS formula for HSL: each channel is read at its own hour of a 12-hour hue wheel
    private const val RED_HOUR = 0
    private const val GREEN_HOUR = 8
    private const val BLUE_HOUR = 4
    private const val RISE_END = 3.0
    private const val FALL_START = 9.0

    private const val DEFAULT_ACCENT = 0x606080
    private const val DEFAULT_PRIMARY = 0x8d7dca
    private const val DEFAULT_DARK = 0x212121

    private const val ACCENT_MIN_L = 0.28
    private const val ACCENT_MAX_L = 0.5
    private const val PRIMARY_MIN_L = 0.3
    private const val PRIMARY_MAX_L = 0.55

    private const val LINEAR_LIMIT = 0.03928
    private const val LINEAR_SLOPE = 12.92
    private const val GAMMA_OFFSET = 0.055
    private const val GAMMA = 2.4
    private const val LUMA_R = 0.2126
    private const val LUMA_G = 0.7152
    private const val LUMA_B = 0.0722

    private const val CHANNELS = 3
    private const val BYTE = 0xFF
    private const val BYTE_BITS = 8
    private const val NIBBLE = 4
    private const val ALPHA_SHIFT = 24
    private const val RED_SHIFT = 16
    private const val GREEN_SHIFT = 8
}
