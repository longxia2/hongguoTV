// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.hypot

/** Own touchscreen gestures on the video surface. The overlay's controls receive their own touches. */
internal fun View.installEpisodeSwipe(
    onSwipe: (direction: Int, downTime: Long) -> Unit,
    onSingleTap: () -> Unit = { performClick() },
    onDoubleTap: (() -> Unit)? = null,
    onLongPressStart: (() -> Unit)? = null,
    onLongPressEnd: (() -> Unit)? = null,
    onSeekStart: (() -> Unit)? = null,
    onSeekMove: ((fraction: Float) -> Unit)? = null,
    onSeekEnd: ((fraction: Float, commit: Boolean) -> Unit)? = null,
) {
    val density = resources.displayMetrics.density
    val threshold = 50 * density
    val edge = 24 * density
    val config = ViewConfiguration.get(context)
    val tapSlop = config.scaledTouchSlop
    val doubleTapSlop = config.scaledDoubleTapSlop
    val doubleTapMs = ViewConfiguration.getDoubleTapTimeout().toLong()
    val longPressMs = 350L

    var startX = 0f
    var startY = 0f
    var lastTapUpAt = 0L
    var lastTapX = 0f
    var lastTapY = 0f
    var canVerticalSwipe = false
    var canHorizontalSeek = false
    var canTap = false
    var gesture = 0 // 0 = none, 1 = long-press, 2 = horizontal seek
    var longPressRunnable: Runnable? = null
    var singleTapRunnable: Runnable? = null

    fun cancelLongPress() {
        longPressRunnable?.let(::removeCallbacks)
        longPressRunnable = null
    }

    fun cancelPendingSingleTap() {
        singleTapRunnable?.let(::removeCallbacks)
        singleTapRunnable = null
    }

    fun endActiveGesture(commitSeek: Boolean, dx: Float) {
        when (gesture) {
            1 -> onLongPressEnd?.invoke()
            2 -> {
                val fraction = (dx / width.coerceAtLeast(1)).coerceIn(-1f, 1f)
                onSeekEnd?.invoke(fraction, commitSeek)
            }
        }
        gesture = 0
    }

    addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) {
            cancelLongPress()
            cancelPendingSingleTap()
            endActiveGesture(commitSeek = false, dx = 0f)
        }
    })

    setOnTouchListener { view, event ->
        if (!event.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)) return@setOnTouchListener false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelLongPress()
                startX = event.x
                startY = event.y
                canTap = true
                gesture = 0
                val insideX = startX in edge..(view.width - edge)
                val insideY = startY in edge..(view.height - edge)
                canVerticalSwipe = insideX && insideY
                canHorizontalSeek = insideX && onSeekStart != null && onSeekMove != null && onSeekEnd != null
                if (onLongPressStart != null) {
                    val trigger = Runnable {
                        longPressRunnable = null
                        cancelPendingSingleTap()
                        canTap = false
                        gesture = 1
                        onLongPressStart()
                    }
                    longPressRunnable = trigger
                    view.postDelayed(trigger, longPressMs)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.x - startX
                val dy = event.y - startY
                when (gesture) {
                    1 -> Unit
                    2 -> {
                        val fraction = (dx / view.width.coerceAtLeast(1)).coerceIn(-1f, 1f)
                        onSeekMove?.invoke(fraction)
                    }
                    else -> {
                        if (abs(dx) > tapSlop || abs(dy) > tapSlop) {
                            canTap = false
                            cancelLongPress()
                            if (canHorizontalSeek && abs(dx) > abs(dy) * 1.2f && abs(dx) > tapSlop) {
                                cancelPendingSingleTap()
                                gesture = 2
                                onSeekStart?.invoke()
                                val fraction = (dx / view.width.coerceAtLeast(1)).coerceIn(-1f, 1f)
                                onSeekMove?.invoke(fraction)
                            }
                        }
                    }
                }
            }
            MotionEvent.ACTION_UP -> {
                cancelLongPress()
                val dx = event.x - startX
                val dy = event.y - startY
                when {
                    gesture == 1 -> endActiveGesture(commitSeek = false, dx = dx)
                    gesture == 2 -> endActiveGesture(commitSeek = true, dx = dx)
                    canVerticalSwipe && abs(dy) > threshold && abs(dy) > abs(dx) -> {
                        cancelPendingSingleTap()
                        onSwipe(if (dy < 0) 1 else -1, event.downTime)
                    }
                    canTap && abs(dx) <= tapSlop && abs(dy) <= tapSlop -> {
                        if (onDoubleTap == null) {
                            onSingleTap()
                        } else if (
                            singleTapRunnable != null &&
                            (event.eventTime - lastTapUpAt) <= doubleTapMs &&
                            hypot(event.x - lastTapX, event.y - lastTapY) <= doubleTapSlop
                        ) {
                            cancelPendingSingleTap()
                            lastTapUpAt = 0L
                            onDoubleTap()
                        } else {
                            cancelPendingSingleTap()
                            lastTapUpAt = event.eventTime
                            lastTapX = event.x
                            lastTapY = event.y
                            val tap = Runnable {
                                singleTapRunnable = null
                                onSingleTap()
                            }
                            singleTapRunnable = tap
                            view.postDelayed(tap, doubleTapMs)
                        }
                    }
                }
                canTap = false
                canVerticalSwipe = false
                canHorizontalSeek = false
            }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_CANCEL -> {
                cancelLongPress()
                cancelPendingSingleTap()
                endActiveGesture(commitSeek = false, dx = 0f)
                canTap = false
                canVerticalSwipe = false
                canHorizontalSeek = false
            }
        }
        true
    }
}
