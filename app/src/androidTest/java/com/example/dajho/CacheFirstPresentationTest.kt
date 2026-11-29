package com.example.dajho

import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Controlled transport gate: no server writes or changes to the signed-in application's database. */
@RunWith(AndroidJUnit4::class)
class CacheFirstPresentationTest {
    @Test fun localRowsStayVisibleDuringSlowTransportAndOnlyMissingCacheShowsSkeleton() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val context=instrumentation.targetContext
        for(hasCache in listOf(true,false)) {
            val name="loading-instrumented-${java.util.UUID.randomUUID()}.db"
            val db=DajhoDatabase.forTesting(context,name)
            val owner="presentation-test"
            val original=listOf(VarianteDto(id=11,sucursal_id=3,stock_actual=6))
            if(hasCache) db.saveBranchVariants(owner,7,3,original)
            try {
                ActivityScenario.launch(RestorationHostActivity::class.java).use { scenario ->
                    val gate=CompletableDeferred<List<VarianteDto>>()
                    val initial=CountDownLatch(1)
                    val updated=CountDownLatch(1)
                    lateinit var skeleton:SkeletonLoadingView
                    lateinit var label:TextView
                    scenario.onActivity { host ->
                        val body=LinearLayout(host).apply {orientation=LinearLayout.VERTICAL}
                        label=TextView(host)
                        skeleton=SkeletonLoadingView(host)
                        body.addView(label);body.addView(skeleton,LinearLayout.LayoutParams(-1,600))
                        host.setContentView(body)
                        val started=SystemClock.elapsedRealtime()
                        host.lifecycleScope.launch {
                            cacheFirstLoad(
                                local={if(db.hasBranchCache(owner,7,3)) db.branchVariants(owner,7,3) else null},
                                online={true},
                                remote={gate.await()}
                            ).collect { snapshot ->
                                skeleton.visibility=if(snapshot.initialLoading) View.VISIBLE else View.GONE
                                snapshot.value?.let {
                                    label.text=if(it.isEmpty()) "Inventario vacío" else "Stock: ${it.single().stock_actual}"
                                }
                                if(snapshot.refreshing) {
                                    android.util.Log.d("CacheFirstTest","Primera presentación: ${SystemClock.elapsedRealtime()-started} ms; caché=$hasCache")
                                    initial.countDown()
                                } else updated.countDown()
                            }
                        }
                    }
                    assertTrue(initial.await(3,TimeUnit.SECONDS))
                    instrumentation.waitForIdleSync()
                    scenario.onActivity {
                        assertFalse(gate.isCompleted)
                        assertEquals(if(hasCache) View.GONE else View.VISIBLE,skeleton.visibility)
                        if(hasCache) assertEquals("Stock: 6",label.text.toString())
                    }
                    // The response is deliberately held until the cached UI has been asserted.
                    gate.complete(if(hasCache) original.map {it.copy(stock_actual=4)} else emptyList())
                    assertTrue(updated.await(3,TimeUnit.SECONDS))
                    scenario.onActivity {
                        assertEquals(View.GONE,skeleton.visibility)
                        assertEquals(if(hasCache) "Stock: 4" else "Inventario vacío",label.text.toString())
                    }
                }
            } finally {
                db.close();context.deleteDatabase(name)
            }
        }
    }
}
