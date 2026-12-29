// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.core

object PlaybackSpeed {
    val options = listOf(0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 3f)
    val longPressOptions = listOf(1.5f, 2f, 2.5f, 3f)
    const val DEFAULT_LONG_PRESS = 2f

    fun normalize(value: Float) = value.takeIf { it in options } ?: 1f

    fun normalizeLongPress(value: Float) = value.takeIf { it in longPressOptions } ?: DEFAULT_LONG_PRESS

    fun label(value: Float) = value.toString().removeSuffix(".0") + "×"
}
