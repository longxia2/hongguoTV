package com.hongguotv.nativeapp

import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.LinearLayout
import android.widget.TextView
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [21, 26], qualifiers = "w960dp-h540dp-land-mdpi")
@LooperMode(LooperMode.Mode.PAUSED)
class TouchControlsTest {
    private fun fixture(icon: Boolean = false, test: (TextView, () -> Int) -> Unit) {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        val activity = controller.get()
        var clicks = 0
        try {
            val callback: () -> Unit = { clicks++ }
            val button = if (icon) PlaybackIconButton(activity, "episodes").apply {
                setOnClickListener { clicks++ }
            } else MainActivity::class.java.getDeclaredMethod(
                "button", String::class.java, Boolean::class.javaPrimitiveType, kotlin.jvm.functions.Function0::class.java,
            ).apply { isAccessible = true }.invoke(activity, "打开菜单", false, callback) as TextView
            val anchor = TextView(activity).apply { isFocusableInTouchMode = true }
            val content = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                addView(anchor, LinearLayout.LayoutParams(240, 60))
                addView(button, LinearLayout.LayoutParams(240, 60))
            }
            activity.setContentView(content)
            controller.visible()
            content.measure(View.MeasureSpec.makeMeasureSpec(960, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY))
            content.layout(0, 0, 960, 540)
            assertTrue(anchor.requestFocus())
            assertFalse(button.hasFocus())
            test(button) { clicks }
        } finally {
            controller.destroy()
        }
    }

    private fun touch(button: View, action: Int, start: Long) {
        val event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, 20f, 20f, 0)
        try { assertTrue(button.dispatchTouchEvent(event)) } finally { event.recycle() }
    }

    @Test fun firstTapActivatesAnUnfocusedMenuButtonExactlyOnce() = fixture { button, clicks ->
        val start = SystemClock.uptimeMillis()
        touch(button, MotionEvent.ACTION_DOWN, start)
        touch(button, MotionEvent.ACTION_UP, start)
        ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        assertEquals(1, clicks())
    }

    @Test fun firstTapActivatesAnUnfocusedPlaybackIcon() = fixture(icon = true) { button, clicks ->
        val start = SystemClock.uptimeMillis()
        touch(button, MotionEvent.ACTION_DOWN, start)
        touch(button, MotionEvent.ACTION_UP, start)
        ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        assertEquals(1, clicks())
    }

    @Test fun firstTapSelectsAnUnfocusedDialogOption() {
        val controller = Robolectric.buildActivity(android.app.Activity::class.java).setup()
        val tools = TvTools(controller.get())
        var chosen = -1
        try {
            tools.choose("启动页面", listOf("首页", "找剧"), null, { chosen = it }, selected = 0)
            val dialog = org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()
            val root = dialog.window!!.decorView
            val option = root.findViewWithTag<View>("choice-1")
            assertFalse(option.hasFocus())
            val start = SystemClock.uptimeMillis()
            touch(option, MotionEvent.ACTION_DOWN, start)
            touch(option, MotionEvent.ACTION_UP, start)
            ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
            assertEquals(1, chosen)
            assertFalse(tools.showing)
        } finally {
            tools.destroy()
            controller.pause().stop().destroy()
        }
    }

    @Test fun cancelledTouchDoesNotActivateMenuButton() = fixture { button, clicks ->
        val start = SystemClock.uptimeMillis()
        touch(button, MotionEvent.ACTION_DOWN, start)
        touch(button, MotionEvent.ACTION_CANCEL, start)
        ShadowLooper.idleMainLooper(100, TimeUnit.MILLISECONDS)
        assertEquals(0, clicks())
    }

    @Test fun remoteFocusAndConfirmStillActivateMenuButton() = fixture { button, clicks ->
        assertTrue(button.requestFocus())
        assertTrue(button.hasFocus())
        button.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        button.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(1, clicks())
    }

    private fun screenTouch(view: View, action: Int, downTime: Long, x: Float, y: Float) {
        val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, x, y, 0).apply {
            source = InputDevice.SOURCE_TOUCHSCREEN
        }
        try {
            assertTrue(view.dispatchTouchEvent(event))
        } finally {
            event.recycle()
        }
    }

    private fun setupSurface(
        onSwipe: (Int, Long) -> Unit = { _, _ -> },
        onSingleTap: () -> Unit = {},
        onDoubleTap: () -> Unit = {},
        onLongPressStart: () -> Unit = {},
        onLongPressEnd: () -> Unit = {},
        onSeekStart: () -> Unit = {},
        onSeekMove: (Float) -> Unit = {},
        onSeekEnd: (Float, Boolean) -> Unit = { _, _ -> },
        test: (View) -> Unit,
    ) {
        val controller = Robolectric.buildActivity(android.app.Activity::class.java).setup()
        try {
            val view = View(controller.get()).apply {
                installEpisodeSwipe(
                    onSwipe = onSwipe,
                    onSingleTap = onSingleTap,
                    onDoubleTap = onDoubleTap,
                    onLongPressStart = onLongPressStart,
                    onLongPressEnd = onLongPressEnd,
                    onSeekStart = onSeekStart,
                    onSeekMove = onSeekMove,
                    onSeekEnd = onSeekEnd,
                )
            }
            controller.get().setContentView(view)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(960, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(540, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, 960, 540)
            test(view)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    @Test fun singleAndDoubleTapOnSurfaceAreDistinguished() {
        var singles = 0
        var doubles = 0
        val doubleTapTimeout = ViewConfiguration.getDoubleTapTimeout().toLong()
        setupSurface(onSingleTap = { singles++ }, onDoubleTap = { doubles++ }) { view ->
            val t1 = SystemClock.uptimeMillis()
            screenTouch(view, MotionEvent.ACTION_DOWN, t1, 480f, 270f)
            screenTouch(view, MotionEvent.ACTION_UP, t1, 480f, 270f)
            ShadowLooper.idleMainLooper(doubleTapTimeout + 50L, TimeUnit.MILLISECONDS)
            assertEquals(1, singles)
            assertEquals(0, doubles)

            val t2 = SystemClock.uptimeMillis()
            screenTouch(view, MotionEvent.ACTION_DOWN, t2, 480f, 270f)
            screenTouch(view, MotionEvent.ACTION_UP, t2, 480f, 270f)
            ShadowLooper.idleMainLooper(80L, TimeUnit.MILLISECONDS)
            val t3 = SystemClock.uptimeMillis()
            screenTouch(view, MotionEvent.ACTION_DOWN, t3, 482f, 271f)
            screenTouch(view, MotionEvent.ACTION_UP, t3, 482f, 271f)
            ShadowLooper.idleMainLooper(doubleTapTimeout + 50L, TimeUnit.MILLISECONDS)
            assertEquals(1, singles)
            assertEquals(1, doubles)
        }
    }

    @Test fun longPressOnSurfaceStartsAndStopsSpeedBoost() {
        var starts = 0
        var ends = 0
        var singles = 0
        setupSurface(
            onSingleTap = { singles++ },
            onLongPressStart = { starts++ },
            onLongPressEnd = { ends++ },
        ) { view ->
            val start = SystemClock.uptimeMillis()
            screenTouch(view, MotionEvent.ACTION_DOWN, start, 480f, 270f)
            ShadowLooper.idleMainLooper(400L, TimeUnit.MILLISECONDS)
            assertEquals(1, starts)
            assertEquals(0, ends)
            screenTouch(view, MotionEvent.ACTION_UP, start, 480f, 270f)
            assertEquals(1, ends)
            assertEquals(0, singles)
        }
    }

    @Test fun horizontalSwipeOnSurfaceSeeksAndCommits() {
        var started = 0
        var lastFraction = 0f
        var committed = false
        var ended = 0
        setupSurface(
            onSeekStart = { started++ },
            onSeekMove = { lastFraction = it },
            onSeekEnd = { f, c -> ended++; lastFraction = f; committed = c },
        ) { view ->
            val start = SystemClock.uptimeMillis()
            screenTouch(view, MotionEvent.ACTION_DOWN, start, 200f, 270f)
            screenTouch(view, MotionEvent.ACTION_MOVE, start, 440f, 270f)
            assertEquals(1, started)
            assertTrue(lastFraction > 0.2f)
            screenTouch(view, MotionEvent.ACTION_UP, start, 440f, 270f)
            assertEquals(1, ended)
            assertTrue(committed)
        }
    }

    @Test fun verticalSwipeOnSurfaceChangesEpisode() {
        var swipeDir = 0
        setupSurface(onSwipe = { dir, _ -> swipeDir = dir }) { view ->
            val start = SystemClock.uptimeMillis()
            screenTouch(view, MotionEvent.ACTION_DOWN, start, 480f, 360f)
            screenTouch(view, MotionEvent.ACTION_MOVE, start, 480f, 200f)
            screenTouch(view, MotionEvent.ACTION_UP, start, 480f, 200f)
            assertEquals(1, swipeDir)
        }
    }
}
