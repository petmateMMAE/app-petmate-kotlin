package mx.petmate.app.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mx.petmate.app.core.log.Logger
import mx.petmate.app.data.push.NotificationPreferencesStore
import mx.petmate.app.data.push.PreferencesSync
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.NotificationSettingsApiService
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.push.NotificationCategory
import mx.petmate.app.domain.push.NotificationPreferences
import mx.petmate.app.domain.repository.AuthRepository
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit

/**
 * Ajustes legibles sin conexion (spec 017, T-005, C-11).
 *
 * Se usa un DataStore de verdad sobre un archivo temporal, no un doble: lo que se comprueba es justamente que
 * el valor queda en disco y se vuelve a leer, y un doble en memoria no demostraria eso.
 *
 * No hay red en ninguna prueba: si los ajustes necesitaran el servidor para leerse, todas fallarian.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryImplTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun newFile() = folder.newFolder().resolve("prefs.preferences_pb")

    private val server = MockWebServer().apply {
        // Sin red util: todo responde 500, que es lo que ve el telefono cuando el servidor no contesta.
        dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = MockResponse().setResponseCode(500)
        }
        start()
    }

    @After
    fun tearDown() = server.shutdown()

    private fun repository(scope: CoroutineScope, file: File): SettingsRepositoryImpl {
        val store =
            NotificationPreferencesStore(PreferenceDataStoreFactory.create(scope = scope, produceFile = { file }))
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/api/v1/"))
            .addConverterFactory(Json { ignoreUnknownKeys = true }.asConverterFactory("application/json".toMediaType()))
            .build()
        val session: SessionStore = mockk(relaxed = true)
        every { session.readAccessToken() } returns "acc-1"
        every { session.readRefreshToken() } returns "ref-1"
        val caller =
            AuthorizedCaller(
                retrofit.create(AuthApiService::class.java),
                session,
                mockk<AuthRepository>(relaxed = true)
            )
        val sync =
            PreferencesSync(
                retrofit.create(NotificationSettingsApiService::class.java),
                caller,
                store,
                mockk<Logger>(relaxed = true)
            )
        return SettingsRepositoryImpl(store, sync)
    }

    @Test
    fun `sin nada guardado devuelve los valores por defecto`() = runTest(UnconfinedTestDispatcher()) {
        val preferences = repository(backgroundScope, newFile()).observeNotificationPreferences().first()
        assertEquals(NotificationPreferences.DEFAULT, preferences)
    }

    @Test
    fun `apagar una categoria se refleja al observar`() = runTest(UnconfinedTestDispatcher()) {
        val repository = repository(backgroundScope, newFile())
        repository.setNotification(NotificationCategory.Health, on = false)
        val preferences = repository.observeNotificationPreferences().first()
        assertFalse(preferences.isEnabled(NotificationCategory.Health))
    }

    @Test
    fun `lo guardado sobrevive a cerrar y abrir la app`() = runTest(UnconfinedTestDispatcher()) {
        val file = newFile()
        // DataStore no admite dos instancias sobre el mismo archivo a la vez, asi que la primera se cancela:
        // eso es justamente lo que pasa cuando la app se cierra y suelta el archivo.
        val closedApp = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
        repository(closedApp, file).setNotification(NotificationCategory.News, on = true)
        closedApp.cancel()

        val reopened = repository(backgroundScope, file).observeNotificationPreferences().first()
        assertTrue(reopened.isEnabled(NotificationCategory.News))
    }

    @Test
    fun `seguridad sigue encendida aunque se pida apagarla`() = runTest(UnconfinedTestDispatcher()) {
        val repository = repository(backgroundScope, newFile())
        val saved = repository.setNotification(NotificationCategory.Security, on = false)
        assertTrue(saved.isEnabled(NotificationCategory.Security))
    }

    @Test
    fun `apagar una categoria tambien se manda al servidor y, si falla, sigue guardada en el telefono`() =
        runTest(UnconfinedTestDispatcher()) {
            val repository = repository(backgroundScope, newFile())

            val saved = repository.setNotification(NotificationCategory.Health, on = false)

            assertEquals("Debe haber intentado enviarlo.", 1, server.requestCount)
            assertFalse("El 500 no debe deshacer el cambio local.", saved.isEnabled(NotificationCategory.Health))
            assertFalse(repository.observeNotificationPreferences().first().isEnabled(NotificationCategory.Health))
        }
}
