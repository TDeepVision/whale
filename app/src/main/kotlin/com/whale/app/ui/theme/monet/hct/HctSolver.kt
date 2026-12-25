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
// Condensed from material-color-utilities.
package com.whale.app.ui.theme.monet.hct

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/** Finds the sRGB color for a CAM16 hue and chroma at an L* tone. Points are linear RGB, 0..100 per channel. */
internal object HctSolver {
    private val SCALED_DISCOUNT_FROM_LINRGB = arrayOf(
        doubleArrayOf(0.001200833568784504, 0.002389694492170889, 0.0002795742885861124),
        doubleArrayOf(0.0005891086651375999, 0.0029785502573438758, 0.0003270666104008398),
        doubleArrayOf(0.00010146692491640572, 0.0005364214359186694, 0.0032979401770712076),
    )
    private val LINRGB_FROM_SCALED_DISCOUNT = arrayOf(
        doubleArrayOf(1373.2198709594231, -1100.4251190754821, -7.278681089101213),
        doubleArrayOf(-271.815969077903, 559.6580465940733, -32.46047482791194),
        doubleArrayOf(1.9622899599665666, -57.173814538844006, 308.7233197812385),
    )
    private const val Y_FROM_R = 0.2126
    private const val Y_FROM_G = 0.7152
    private const val Y_FROM_B = 0.0722

    /** The linear values where a rounded sRGB channel changes. */
    private val CRITICAL_PLANES = DoubleArray(255) { linearized(it + 0.5) }

    /** When the chroma is out of reach, hue and tone are kept and the chroma is as high as possible. */
    fun solveToInt(hueDegrees: Double, chroma: Double, lstar: Double): Int {
        val y = yFromLstar(lstar)
        if (chroma < 0.0001 || lstar < 0.0001 || lstar > 99.9999) return argbFromLinear(y, y, y)
        val hue = hueDegrees.mod(360.0) / 180 * PI
        val (r, g, b) = findResultByJ(hue, chroma, y) ?: bisectToLimit(y, hue)
        return argbFromLinear(r, g, b)
    }

    /** Newton's method on the CAM16 lightness J; null when the color lies outside sRGB. */
    private fun findResultByJ(hue: Double, chroma: Double, y: Double): DoubleArray? {
        val vc = ViewingConditions
        val tInnerCoeff = 1 / (1.64 - 0.29.pow(vc.n)).pow(0.73)
        val p1 = 0.25 * (cos(hue + 2.0) + 3.8) * (50000.0 / 13.0) * vc.nc * vc.nbb
        val hSin = sin(hue)
        val hCos = cos(hue)
        var j = sqrt(y) * 11.0
        for (round in 0..4) {
            val jNormalized = j / 100.0
            val alpha = if (j == 0.0) 0.0 else chroma / sqrt(jNormalized)
            val t = (alpha * tInnerCoeff).pow(1.0 / 0.9)
            val p2 = vc.aw * jNormalized.pow(1.0 / vc.c / vc.z) / vc.nbb
            val gamma = 23.0 * (p2 + 0.305) * t / (23.0 * p1 + 11 * t * hCos + 108.0 * t * hSin)
            val a = gamma * hCos
            val b = gamma * hSin
            val rgb = multiply(
                doubleArrayOf(
                    inverseAdaptation((460.0 * p2 + 451.0 * a + 288.0 * b) / 1403.0),
                    inverseAdaptation((460.0 * p2 - 891.0 * a - 261.0 * b) / 1403.0),
                    inverseAdaptation((460.0 * p2 - 220.0 * a - 6300.0 * b) / 1403.0),
                ),
                LINRGB_FROM_SCALED_DISCOUNT,
            )
            if (rgb.any { it < 0 }) return null
            val found = Y_FROM_R * rgb[0] + Y_FROM_G * rgb[1] + Y_FROM_B * rgb[2]
            if (found <= 0) return null
            if (round == 4 || abs(found - y) < 0.002) return rgb.takeIf { point -> point.all { it <= 100.01 } }
            // 2 * f(j) / j approximates f'(j).
            j -= (found - y) * j / (2 * found)
        }
        return null
    }

    /** The point with this Y and hue on the surface of the RGB cube. */
    private fun bisectToLimit(y: Double, targetHue: Double): DoubleArray {
        var (left, right) = bisectToSegment(y, targetHue)
        var leftHue = hueOf(left)
        for (axis in 0..2) {
            if (left[axis] == right[axis]) continue
            fun below(x: Double) = floor(delinearized(x) - 0.5).toInt()
            fun above(x: Double) = ceil(delinearized(x) - 0.5).toInt()
            val rising = left[axis] < right[axis]
            var leftPlane = if (rising) below(left[axis]) else above(left[axis])
            var rightPlane = if (rising) above(right[axis]) else below(right[axis])
            for (i in 0..7) {
                if (abs(rightPlane - leftPlane) <= 1) break
                val middlePlane = floor((leftPlane + rightPlane) / 2.0).toInt()
                val t = (CRITICAL_PLANES[middlePlane] - left[axis]) / (right[axis] - left[axis])
                val middle = DoubleArray(3) { left[it] + (right[it] - left[it]) * t }
                val middleHue = hueOf(middle)
                if (areInCyclicOrder(leftHue, targetHue, middleHue)) {
                    right = middle
                    rightPlane = middlePlane
                } else {
                    left = middle
                    leftHue = middleHue
                    leftPlane = middlePlane
                }
            }
        }
        return DoubleArray(3) { (left[it] + right[it]) / 2 }
    }

    /** The edge of the Y plane's cut through the RGB cube that contains the hue. */
    private fun bisectToSegment(y: Double, targetHue: Double): Pair<DoubleArray, DoubleArray> {
        val vertices = (0..11).mapNotNull { vertex(y, it) }
        var left = vertices.first()
        var right = left
        var leftHue = hueOf(left)
        var rightHue = leftHue
        vertices.drop(1).forEachIndexed { index, middle ->
            val middleHue = hueOf(middle)
            if (index == 0 || areInCyclicOrder(leftHue, middleHue, rightHue)) {
                if (areInCyclicOrder(leftHue, targetHue, middleHue)) {
                    right = middle
                    rightHue = middleHue
                } else {
                    left = middle
                    leftHue = middleHue
                }
            }
        }
        return left to right
    }

    /** Where the Y plane meets the [n]th of the cube's 12 edges, if it does. */
    private fun vertex(y: Double, n: Int): DoubleArray? {
        val a = if (n % 4 <= 1) 0.0 else 100.0
        val b = if (n % 2 == 0) 0.0 else 100.0
        val point = when (n / 4) {
            0 -> doubleArrayOf((y - a * Y_FROM_G - b * Y_FROM_B) / Y_FROM_R, a, b)
            1 -> doubleArrayOf(b, (y - b * Y_FROM_R - a * Y_FROM_B) / Y_FROM_G, a)
            else -> doubleArrayOf(a, b, (y - a * Y_FROM_R - b * Y_FROM_G) / Y_FROM_B)
        }
        return point.takeIf { it[n / 4] in 0.0..100.0 }
    }

    private fun hueOf(rgb: DoubleArray): Double {
        val (r, g, b) = multiply(rgb, SCALED_DISCOUNT_FROM_LINRGB).map { component ->
            val factor = abs(component).pow(0.42)
            sign(component) * 400.0 * factor / (factor + 27.13)
        }
        return atan2((r + g - 2.0 * b) / 9.0, (11.0 * r + -12.0 * g + b) / 11.0)
    }

    private fun areInCyclicOrder(a: Double, b: Double, c: Double): Boolean {
        fun positive(angle: Double) = (angle + PI * 8) % (PI * 2)
        return positive(b - a) < positive(c - a)
    }

    private fun inverseAdaptation(adapted: Double): Double {
        val magnitude = abs(adapted)
        return sign(adapted) * max(0.0, 27.13 * magnitude / (400.0 - magnitude)).pow(1.0 / 0.42)
    }

    private fun multiply(row: DoubleArray, matrix: Array<DoubleArray>) =
        DoubleArray(3) { row[0] * matrix[it][0] + row[1] * matrix[it][1] + row[2] * matrix[it][2] }
}
