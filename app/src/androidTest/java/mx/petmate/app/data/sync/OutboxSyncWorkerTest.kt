package mx.petmate.app.data.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** El Worker real de la cola sin conexion, con la app y Hilt reales (spec 005, D-02). */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class OutboxSyncWorkerTest {

    @get:Rule
    val hilt = HiltAndroidRule(this)

    @Before
    fun setUp() = hilt.inject()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun el_worker_obtiene_el_ejecutor_por_hilt_y_termina_bien_con_la_cola_vacia() {
        val worker = TestListenableWorkerBuilder<OutboxSyncWorker>(context).build()

        val result = kotlinx.coroutines.runBlocking { worker.doWork() }

        assertEquals(ListenableWorker.Result.success(), result)
    }

    @Test
    fun kick_y_schedulePeriodic_dejan_el_trabajo_registrado_en_WorkManager() {
        OutboxSyncWorker.kick(context)
        OutboxSyncWorker.schedulePeriodic(context)

        val manager = WorkManager.getInstance(context)
        assertTrue(manager.getWorkInfosForUniqueWork("outbox-sync").get().isNotEmpty())
        assertTrue(manager.getWorkInfosForUniqueWork("outbox-sync-periodic").get().isNotEmpty())
    }
}
