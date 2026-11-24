package com.example.dajho

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProviderLocationStoreTest {
    @Test fun locationsSurviveReopeningAndStayWithinBusiness() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val a = ProviderLocationStore(context, 9000000001L)
        val b = ProviderLocationStore(context, 9000000002L)
        val pin = ProviderLocation(987654L, "Guaranda", GeoPoint(-1.59, -79.0))
        val pinNoAddress = ProviderLocation(987655L, "", GeoPoint(-1.59, -79.0))
        try {
            a.save(pin)
            a.save(pinNoAddress)
            assertEquals(pin, ProviderLocationStore(context, 9000000001L).all().single { it.providerId == pin.providerId })
            assertEquals(pinNoAddress, ProviderLocationStore(context, 9000000001L).all().single { it.providerId == pinNoAddress.providerId })
            assertFalse(b.all().any { it.providerId == pin.providerId })
        } finally {
            a.remove(pin.providerId)
            a.remove(pinNoAddress.providerId)
            b.remove(pin.providerId)
            b.remove(pinNoAddress.providerId)
        }
    }
}
