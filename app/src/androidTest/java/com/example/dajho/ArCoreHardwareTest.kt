package com.example.dajho

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.ar.core.ArCoreApk
import com.google.ar.core.AugmentedImageDatabase
import com.google.ar.core.Config
import com.google.ar.core.Session
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real hardware probe. It does not claim image recognition or physical tracking. */
@RunWith(AndroidJUnit4::class)
class ArCoreHardwareTest {
    @Test fun installedArCoreAcceptsShelfMarkerAndResumesTheRealCamera() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        check(context.packageName.endsWith(".validation")) { "Esta prueba solo puede ejecutarse en la app aislada" }
        instrumentation.uiAutomation.executeShellCommand(
            "pm grant ${context.packageName} ${Manifest.permission.CAMERA}"
        ).use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).readBytes() }
        assertEquals(PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(Manifest.permission.CAMERA))
        ActivityScenario.launch(RestorationHostActivity::class.java).use {
            var availability = ArCoreApk.getInstance().checkAvailability(context)
            val deadline = SystemClock.elapsedRealtime() + 8000
            while (availability.isTransient && SystemClock.elapsedRealtime() < deadline) {
                SystemClock.sleep(100)
                availability = ArCoreApk.getInstance().checkAvailability(context)
            }
            assertTrue("Compatibilidad real: $availability", availability.isSupported)
            assertEquals(ArCoreApk.Availability.SUPPORTED_INSTALLED, availability)
            val session = Session(context)
            try {
                val marker = ShelfMarker.bitmap("dajho-hardware-validation")
                val database = try {
                    AugmentedImageDatabase(session).apply {
                        assertEquals(0, addImage("dajho-hardware-validation", marker, ShelfMarker.WIDTH_METERS))
                    }
                } finally { marker.recycle() }
                session.configure(Config(session).apply {
                    augmentedImageDatabase = database
                    focusMode = Config.FocusMode.AUTO
                    planeFindingMode = Config.PlaneFindingMode.DISABLED
                })
                session.resume()
                assertTrue(session.cameraConfig.imageSize.width > 0)
                session.pause()
            } finally { session.close() }
        }
    }
}
