package com.eventmanager.app.utils.guestlistpdf

/**
 * Power-of-two decode sample size for a [width] x [height] image that will be shown at most
 * [targetMaxSide] px on its longest side: the decoded longest side stays between the target and
 * twice the target, so a huge photo never has to be decoded at full resolution.
 */
fun decodeSampleSize(width: Int, height: Int, targetMaxSide: Int): Int {
    if (width <= 0 || height <= 0 || targetMaxSide <= 0) return 1
    val longest = maxOf(width, height)
    var sample = 1
    while (longest / (sample * 2) >= targetMaxSide) sample *= 2
    return sample
}
