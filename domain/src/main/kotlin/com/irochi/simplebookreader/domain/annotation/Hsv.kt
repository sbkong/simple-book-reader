package com.irochi.simplebookreader.domain.annotation

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A colour by its place round the colour wheel ([hue], 0 to 360), how far it is from grey
 * ([saturation], 0 to 1) and how far from black ([value], 0 to 1). This is how a colour is picked
 * by hand; [InkColor] is how it is kept.
 */
data class Hsv(val hue: Float, val saturation: Float, val value: Float) {
    /** The solid colour this is. */
    fun color(): InkColor {
        val chroma = value * saturation
        val sector = (hue % WHEEL) / SECTOR
        val second = chroma * (1 - abs(sector % 2 - 1))
        val (red, green, blue) = MIXES[sector.toInt().coerceIn(0, MIXES.lastIndex)](chroma, second)
        val lift = value - chroma
        return solid(channel(red + lift), channel(green + lift), channel(blue + lift))
    }
}

/** A solid colour of so much red, green and blue, each from 0 to 255. */
fun solid(red: Int, green: Int, blue: Int): InkColor =
    InkColor(OPAQUE or (red shl RED_SHIFT) or (green shl GREEN_SHIFT) or blue)

val InkColor.red: Int get() = (argb shr RED_SHIFT) and BYTE
val InkColor.green: Int get() = (argb shr GREEN_SHIFT) and BYTE
val InkColor.blue: Int get() = argb and BYTE

/** The colour as six letters and digits, the way it is written on web pages: 1447FF. */
fun InkColor.hex(): String = "%06X".format(argb and RGB)

/** The solid colour written as six letters and digits, with or without a # before them; null for anything else. */
fun colorOfHex(text: String): InkColor? {
    val digits = text.trim().removePrefix("#")
    return digits.takeIf { it.length == HEX_DIGITS }?.toIntOrNull(HEX)?.let { InkColor(OPAQUE or it) }
}

/** Where the colour is on the wheel, and how grey and how dark it is. A grey has no hue; it is given 0. */
fun InkColor.hsv(): Hsv {
    val parts = listOf(red, green, blue).map { it / BYTE.toFloat() }
    val most = parts.max()
    val spread = most - parts.min()
    val hue = when {
        spread == 0f -> 0f
        most == parts[0] -> SECTOR * (((parts[1] - parts[2]) / spread + SECTORS) % SECTORS)
        most == parts[1] -> SECTOR * ((parts[2] - parts[0]) / spread + 2)
        else -> SECTOR * ((parts[0] - parts[1]) / spread + GREEN_TO_BLUE)
    }
    return Hsv(hue, if (most == 0f) 0f else spread / most, most)
}

private fun channel(share: Float): Int = (share * BYTE).roundToInt().coerceIn(0, BYTE)

/** How the strong part and the second part of a colour fall to red, green and blue in each sixth of the wheel. */
private val MIXES: List<(Float, Float) -> Triple<Float, Float, Float>> = listOf(
    { strong, second -> Triple(strong, second, 0f) },
    { strong, second -> Triple(second, strong, 0f) },
    { strong, second -> Triple(0f, strong, second) },
    { strong, second -> Triple(0f, second, strong) },
    { strong, second -> Triple(second, 0f, strong) },
    { strong, second -> Triple(strong, 0f, second) },
)

private const val OPAQUE = 0xFF000000.toInt()
private const val RGB = 0x00FFFFFF
private const val BYTE = 255
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val HEX = 16
private const val HEX_DIGITS = 6
private const val WHEEL = 360f
private const val SECTOR = 60f
private const val SECTORS = 6
private const val GREEN_TO_BLUE = 4
