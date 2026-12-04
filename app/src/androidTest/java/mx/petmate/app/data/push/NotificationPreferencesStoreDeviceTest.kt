package mx.petmate.app.data.push

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import mx.petmate.app.domain.push.NotificationCategory
import mx.petmate.app.domain.push.NotificationPreferences
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Preferencias de notificacion en el almacenamiento real del dispositivo (spec 006, T-007, C-02, C-03, C-09).
 *
 * Cerrar la app se simula cancelando el DataStore y abriendo otro sobre el mismo archivo en disco.
 */
@RunWith(AndroidJUnit4::class)
class NotificationPreferencesStoreDeviceTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var file: File
    private val scopes = mutableListOf<CoroutineScope>()

    @Before
    fun setUp() {
        file = File(context.cacheDir, "prefs-prueba-${System.nanoTime()}.preferences_pb")
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        file.delete()
    }

    private fun openApp(): NotificationPreferencesStore {
        val scope = CoroutineScope(Dispatchers.IO + Job()).also { scopes += it }
        return NotificationPreferencesStore(PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }))
    }

    private fun closeApp() {
        // DataStore libera el archivo cuando su corrutina termina: hay que esperar el cierre, no solo pedirlo.
        runBlocking { scopes.forEach { it.coroutineContext[Job]?.cancelAndJoin() } }
        scopes.clear()
    }

    @Test
    fun sin_nada_guardado_se_usan_los_valores_por_defecto() = runBlocking {
        assertEquals(NotificationPreferences.DEFAULT, openApp().current())
    }

    @Test
    fun el_cambio_se_ve_de_inmediato() = runBlocking {
        val store = openApp()

        val saved = store.set(NotificationCategory.Chat, on = false)

        assertFalse(saved.isEnabled(NotificationCategory.Chat))
        assertFalse(store.current().isEnabled(NotificationCategory.Chat))
    }

    @Test
    fun lo_guardado_sobrevive_a_cerrar_y_abrir_la_app() = runBlocking {
        val firstRun = openApp()
        firstRun.set(NotificationCategory.News, on = true)
        firstRun.set(NotificationCategory.Chat, on = false)
        closeApp()

        val reopened = openApp().current()

        assertTrue(reopened.isEnabled(NotificationCategory.News))
        assertFalse(reopened.isEnabled(NotificationCategory.Chat))
    }

    @Test
    fun la_preferencia_de_seguridad_no_se_apaga_ni_despues_de_reabrir() = runBlocking {
        openApp().set(NotificationCategory.Security, on = false)
        closeApp()

        assertTrue(openApp().current().isEnabled(NotificationCategory.Security))
    }

    @Test
    fun un_archivo_danado_no_tumba_la_app_y_vuelve_a_los_valores_por_defecto() = runBlocking {
        file.writeBytes(byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8))

        assertEquals(NotificationPreferences.DEFAULT, openApp().current())
    }
}
