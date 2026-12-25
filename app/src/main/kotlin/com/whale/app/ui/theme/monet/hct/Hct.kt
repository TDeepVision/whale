/*
 * Copyright 2021 Google LLC
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
// Condensed from material-color-utilities: only what turning a hue, chroma and tone into sRGB needs.
package com.whale.app.ui.theme.monet.hct

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt

private const val DELTA = 216.0 / 24389.0
private const val KAPPA = 24389.0 / 27.0

/**
 * A color as CAM16 hue and chroma with the L* tone. L* is linear to human perception: a tone difference of 40
 * guarantees a contrast ratio of at least 3.0, and 50 at least 4.5.
 */
class Hct private constructor(private val argb: Int) {
    val hue: Double
    val chroma: Double
    val tone: Double

    init {
        val r = linearized((argb shr 16 and 255).toDouble())
        val g = linearized((argb shr 8 and 255).toDouble())
        val b = linearized((argb and 255).toDouble())
        val x = 0.41233895 * r + 0.35762064 * g + 0.18051042 * b
        val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
        val z = 0.01932141 * r + 0.11916382 * g + 0.95034478 * b
        tone = lstarFromY(y)

        val vc = ViewingConditions
        val rgb = vc.adapted(x, y, z)
        val (rA, gA, bA) = rgb
        val redGreen = (11.0 * rA + -12.0 * gA + bA) / 11.0
        val yellowBlue = (rA + gA - 2.0 * bA) / 9.0
        val u = (20.0 * rA + 20.0 * gA + 21.0 * bA) / 20.0
        val p2 = (40.0 * rA + 20.0 * gA + bA) / 20.0
        val degrees = atan2(yellowBlue, redGreen) * 180.0 / PI
        hue = if (degrees < 0) degrees + 360.0 else degrees
        val j = 100.0 * (p2 * vc.nbb / vc.aw).pow(vc.c * vc.z)
        val eHue = 0.25 * (cos((if (hue < 20.14) hue + 360 else hue) * PI / 180.0 + 2.0) + 3.8)
        val t = 50000.0 / 13.0 * eHue * vc.nc * vc.nbb * hypot(redGreen, yellowBlue) / (u + 0.305)
        chroma = (1.64 - 0.29.pow(vc.n)).pow(0.73) * t.pow(0.9) * sqrt(j / 100.0)
    }

    fun toInt(): Int = argb

    companion object {
        /** The closest sRGB color; chroma may come out lower when no such color exists at this hue and tone. */
        fun from(hue: Double, chroma: Double, tone: Double): Hct = Hct(HctSolver.solveToInt(hue, chroma, tone))

        fun fromInt(argb: Int): Hct = Hct(argb)
    }
}

/** CAM16 values for sRGB-like viewing: a D65 white point, 200 lux, a mid-grey background and an average surround. */
internal object ViewingConditions {
    const val nc = 1.0
    const val c = 0.69
    private val adaptingLuminance = 200.0 / PI * yFromLstar(50.0) / 100f
    private val discount = (nc * (1.0 - 1.0 / 3.6 * exp((-adaptingLuminance - 42.0) / 92.0))).coerceIn(0.0, 1.0)
    private val fl = (1.0 / (5.0 * adaptingLuminance + 1.0)).let { k ->
        val k4 = k * k * k * k
        k4 * adaptingLuminance + 0.1 * (1.0 - k4) * (1.0 - k4) * cbrt(5.0 * adaptingLuminance)
    }
    val n = yFromLstar(50.0) / 100.0
    val z = 1.48 + sqrt(n)
    val nbb = 0.725 / n.pow(0.2)
    private val white = coneResponse(95.047, 100.0, 108.883)
    private val rgbD = DoubleArray(3) { discount * (100.0 / white[it]) + 1.0 - discount }
    val aw = adapted(95.047, 100.0, 108.883).let { (2.0 * it[0] + it[1] + 0.05 * it[2]) * nbb }

    private fun coneResponse(x: Double, y: Double, z: Double) = doubleArrayOf(
        x * 0.401288 + y * 0.650173 + z * -0.051461,
        x * -0.250268 + y * 1.204414 + z * 0.045854,
        x * -0.002079 + y * 0.048952 + z * 0.953127,
    )

    /** The cone response to an XYZ color after adapting to the light. */
    fun adapted(x: Double, y: Double, z: Double): DoubleArray {
        val cones = coneResponse(x, y, z)
        return DoubleArray(3) {
            val value = rgbD[it] * cones[it]
            val factor = (fl * abs(value) / 100.0).pow(0.42)
            sign(value) * 400.0 * factor / (factor + 27.13)
        }
    }
}

/** An sRGB channel (0..255) as linear light (0..100). */
internal fun linearized(channel: Double): Double {
    val normalized = channel / 255.0
    return if (normalized <= 0.040449936) normalized / 12.92 * 100.0 else ((normalized + 0.055) / 1.055).pow(2.4) * 100.0
}

/** Linear light (0..100) as an sRGB channel (0..255), not rounded. */
internal fun delinearized(component: Double): Double {
    val normalized = component / 100.0
    return (if (normalized <= 0.0031308) normalized * 12.92 else 1.055 * normalized.pow(1.0 / 2.4) - 0.055) * 255.0
}

internal fun argbFromLinear(r: Double, g: Double, b: Double): Int {
    fun channel(component: Double) = delinearized(component).roundToInt().coerceIn(0, 255)
    return 255 shl 24 or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
}

internal fun yFromLstar(lstar: Double): Double {
    val ft = (lstar + 16.0) / 116.0
    val cube = ft * ft * ft
    return 100.0 * if (cube > DELTA) cube else (116 * ft - 16) / KAPPA
}

private fun lstarFromY(y: Double): Double {
    val t = y / 100.0
    return 116.0 * (if (t > DELTA) t.pow(1.0 / 3.0) else (KAPPA * t + 16) / 116) - 16.0
}
