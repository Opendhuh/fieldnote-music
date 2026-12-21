package com.fieldnote.music.core.ui

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Draw a dark field of four crossing ridges for the existing ASCII renderer.
 * Only the source is generated here. The ES 2.0 shader handles movement.
 */
internal fun grassWave(aspect: Float, tint: Int?): Bitmap {
    val w = if (aspect > 1f) (192 * aspect).roundToInt() else 192
    val h = if (aspect < 1f) (192 / aspect).roundToInt() else 192
    val data = IntArray(w * h)
    val salt = Random(614)
    val wide = aspect > 1.15f
    val center = if (wide) .70 else .638
    val amp = if (wide) 1.45 else 1.0
    val stops = if (tint == null) intArrayOf(0x117667, 0x44cc76, 0xbef53e, 0xdbff67, 0x4ed995)
        else intArrayOf(0x235966, tint, 0xf8fce1, tint, 0x396259)
    fun ridge(delta: Double, peak: Double, skirt: Double): Double {
        val t = delta / amp
        val main = .54 / (1 + t * t / (peak * peak))
        return if (t < 0) main else main + .5 / (1 + t * t / (skirt * skirt))
    }
    for (x in 0 until w) {
        val u = x.toDouble() / w
        val a = center + (.045 * sin(7.8 * u + .2) + .041 * sin(3.7 * u + 1.3)) * amp
        val b = center + (.057 * sin(6 * u + 3.1) + .027 * cos(10 * u)) * amp
        val c = center + .07 + sin(5.6 * u + 2.8) * .04 * amp
        val d = center - .06 + .075 * sin(4 * u + .18) * amp
        val rays = .8 + .2 * cos(u * 12)
        val step = (u * 4).toInt()
        val blend = u * 4 - step
        fun channel(shift: Int) = ((stops[step] shr shift) and 255) * (1 - blend) +
            ((stops[step + 1] shr shift) and 255) * blend
        val r = channel(16)
        val g = channel(8)
        val blue = channel(0)
        for (y in 0 until h) {
            val v = y.toDouble() / h
            val j = .003 * sin(38 * u + 12 * v) + .004 * sin(16 * u + 23 * v)
            val one = ridge(v - a - j, .007, .028)
            val two = ridge(v - b + j, .012, .048)
            val three = ridge(v - c - j, .008, .057)
            val four = ridge(v - d + j, .006, .024)
            val f = max(max(.83 * one, .72 * two), max(.48 * three, .31 * four)) +
                .18 * (one + two + three + four)
            val noise = salt.nextDouble()
            val dust = if (noise > .971) .58 else if (noise > .91) .18 else .0
            val value = (f * (.88 + .6 * noise) * rays + .035 + dust).coerceAtMost(1.0)
            data[y * w + x] = Color.rgb((value * r).toInt(), (value * g).toInt(), (value * blue).toInt())
        }
    }
    return Bitmap.createBitmap(data, w, h, Bitmap.Config.ARGB_8888)
}
