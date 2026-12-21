package me.rerere.rikkahub

import android.view.ViewTreeObserver
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Instrumented test, which will execute on an Android device.
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun useAppContext() {
        // Keep this assertion aligned with the current build variant's application ID.
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals(BuildConfig.APPLICATION_ID, appContext.packageName)
    }
    @Test
    fun routeActivityLaunchesAndDrawsFirstFrame() {
        val firstFrameDrawn = CountDownLatch(1)
        ActivityScenario.launch(RouteActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val decorView = activity.window.decorView
                assertTrue("RouteActivity window must be attached", decorView.isAttachedToWindow)
                decorView.viewTreeObserver.addOnDrawListener(object : ViewTreeObserver.OnDrawListener {
                    override fun onDraw() {
                        decorView.post {
                            if (decorView.viewTreeObserver.isAlive) {
                                decorView.viewTreeObserver.removeOnDrawListener(this)
                            }
                            firstFrameDrawn.countDown()
                        }
                    }
                })
                decorView.invalidate()
            }
            assertTrue(
                "RouteActivity did not draw a window frame within 15 seconds",
                firstFrameDrawn.await(15, TimeUnit.SECONDS),
            )
            scenario.onActivity { activity ->
                val decorView = activity.window.decorView
                assertTrue("RouteActivity window must be visible", decorView.isShown)
                assertTrue("RouteActivity window must have a laid-out width", decorView.width > 0)
                assertTrue("RouteActivity window must have a laid-out height", decorView.height > 0)
            }
        }
    }

}
