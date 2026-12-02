package mx.petmate.app.data.push

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mx.petmate.app.core.log.Logger
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.NotificationSettingsApiService
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.push.NotificationCategory
import mx.petmate.app.domain.repository.AuthRepository
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Retrofit

/**
 * Las preferencias viajan al servidor y un fallo no las pierde (spec 006, T-008; C-03).
 *
 * Doble de API con `MockWebServer`, contando las peticiones y leyendo el cuerpo: es la unica forma
 * de afirmar que "el servidor recibe el mismo valor que ve el usuario", que es lo que pide la
 * aceptacion.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PreferencesSyncTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var api: NotificationSettingsApiService
    private lateinit var caller: AuthorizedCaller
    private val sessionStore: SessionStore = mockk(relaxed = true)
    private val authRepository: AuthRepository = mockk(relaxed = true)
    private val logger: Logger = mockk(relaxed = true)
    private val dispatcher = UnconfinedTestDispatcher()

    @org.junit.Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/api/v1/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        every { sessionStore.readAccessToken() } returns "acc-1"
        every { sessionStore.readRefreshToken() } returns "ref-1"
        api = retrofit.create(NotificationSettingsApiService::class.java)
        caller = AuthorizedCaller(retrofit.create(AuthApiService::class.java), sessionStore, authRepository)
    }

    @After
    fun tearDown() = server.shutdown()

    private fun ajustes(
        vaccines: Boolean = true,
        reviews: Boolean = true,
        chat: Boolean = true,
        followups: Boolean = true,
    ) = """{"vaccines":$vaccines,"reviews":$reviews,"chat":$chat,"followups":$followups,""" +
        """"sound":"campana","reminderDaysBefore":7}"""

    private fun ok(data: String) = MockResponse()
        .setResponseCode(200)
        .setHeader("Content-Type", "application/json")
        .setBody("""{"statusCode":200,"message":"ok","data":$data}""")

    private fun <T> conSync(block: suspend (PreferencesSync, NotificationPreferencesStore) -> T) =
        runTest(dispatcher) {
            val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
            val store = NotificationPreferencesStore(
                PreferenceDataStoreFactory.create(
                    scope = scope,
                    produceFile = { folder.newFolder().resolve("prefs.preferences_pb") },
                ),
            )
            try {
                block(PreferencesSync(api, caller, store, logger), store)
            } finally {
                scope.cancel()
            }
        }

    @Test
    fun `apagar una categoria la manda al servidor con el valor que ve el usuario`() = conSync { sync, _ ->
        server.enqueue(ok(ajustes(chat = false)))

        val guardadas = sync.set(NotificationCategory.Chat, false)

        val peticion = server.takeRequest()
        // El contrato declara PUT; como POST el backend responde 405.
        assertEquals("PUT", peticion.method)
        assertEquals("/api/v1/notification-settings/update", peticion.path)
        assertEquals("Bearer acc-1", peticion.getHeader("Authorization"))
        // El servidor recibe `chat:false`, que es exactamente lo que el usuario acaba de apagar.
        assertTrue(peticion.body.readUtf8().contains(""""chat":false"""))
        assertFalse(guardadas.isEnabled(NotificationCategory.Chat))
        assertFalse(sync.tienePendiente)
    }

    @Test
    fun `si el envio falla el cambio no se pierde y queda pendiente`() = conSync { sync, store ->
        server.enqueue(MockResponse().setResponseCode(500).setBody(""))

        val guardadas = sync.set(NotificationCategory.Chat, false)

        // Lo local manda: el usuario apago el chat y tiene que quedar apagado aunque el servidor falle.
        assertFalse("el cambio se guardo en el telefono", guardadas.isEnabled(NotificationCategory.Chat))
        assertFalse(store.current().isEnabled(NotificationCategory.Chat))
        assertTrue("queda anotado para reintentar", sync.tienePendiente)
    }

    @Test
    fun `el reintento manda lo pendiente y lo limpia`() = conSync { sync, _ ->
        server.enqueue(MockResponse().setResponseCode(500).setBody(""))
        sync.set(NotificationCategory.Chat, false)
        server.takeRequest()

        server.enqueue(ok(ajustes(chat = false)))
        val logrado = sync.flushPending()

        assertTrue(logrado)
        assertFalse(sync.tienePendiente)
        assertTrue(server.takeRequest().body.readUtf8().contains(""""chat":false"""))
    }

    @Test
    fun `sin nada pendiente el reintento no gasta una peticion`() = conSync { sync, _ ->
        assertTrue(sync.flushPending())

        assertEquals(0, server.requestCount)
    }

    @Test
    fun `leer del servidor no pisa un cambio local pendiente`() = conSync { sync, store ->
        // Sin red, el usuario apaga el chat.
        server.enqueue(MockResponse().setResponseCode(500).setBody(""))
        sync.set(NotificationCategory.Chat, false)
        server.takeRequest()

        // Vuelve la red. El servidor todavia cree que el chat esta encendido.
        server.enqueue(ok(ajustes(chat = true)))
        val resultado = sync.pull()

        // Gana el telefono: se envia lo local en vez de leer, o el ajuste recien hecho se perderia.
        assertEquals("PUT", server.takeRequest().method)
        assertFalse(resultado.isEnabled(NotificationCategory.Chat))
        assertFalse(store.current().isEnabled(NotificationCategory.Chat))
    }

    @Test
    fun `leer del servidor trae las categorias que si guarda`() = conSync { sync, _ ->
        server.enqueue(ok(ajustes(vaccines = false, followups = true, chat = true)))

        val resultado = sync.pull()

        assertEquals("GET", server.takeRequest().method)
        assertFalse(resultado.isEnabled(NotificationCategory.Health))
        assertTrue(resultado.isEnabled(NotificationCategory.FollowUp))
        // Seguridad nunca se apaga, venga lo que venga del servidor (A-09).
        assertTrue(resultado.isEnabled(NotificationCategory.Security))
    }

    @Test
    fun `un cambio conserva los ajustes del servidor que la app no modela`() = conSync { sync, _ ->
        // Primero se lee: el servidor trae sonido "campana" y 7 dias de aviso, que la app no expone.
        server.enqueue(ok(ajustes()))
        sync.pull()
        server.takeRequest()

        server.enqueue(ok(ajustes(chat = false)))
        sync.set(NotificationCategory.Chat, false)

        // Al mandar el cambio de chat, esos dos campos viajan como estaban: pisarlos con valores
        // inventados borraria algo que la persona configuro en otro lado.
        val cuerpo = server.takeRequest().body.readUtf8()
        assertTrue(cuerpo.contains(""""sound":"campana""""))
        assertTrue(cuerpo.contains(""""reminderDaysBefore":7"""))
    }
}
