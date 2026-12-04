package mx.petmate.app.data.repository

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mx.petmate.app.core.connectivity.ConnectivityObserver
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AiApiService
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.model.AssistantResult
import mx.petmate.app.domain.model.AssistantTurn
import mx.petmate.app.domain.repository.AuthRepository
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit

/** El asistente desde la app (spec 019, adaptada al backend): contrato, errores y sin red. */
@OptIn(ExperimentalCoroutinesApi::class)
class AiRepositoryImplTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val io = dispatcher
        override val default = dispatcher
        override val main = dispatcher
    }
    private val server = MockWebServer().apply { start() }
    private var online = true

    @After
    fun tearDown() = server.shutdown()

    private fun repository(): AiRepositoryImpl {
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
        val connectivity = object : ConnectivityObserver {
            override val isOnline = flowOf(online)
        }
        return AiRepositoryImpl(retrofit.create(AiApiService::class.java), caller, connectivity, dispatchers)
    }

    private fun json(status: Int, body: String) =
        MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body)

    @Test
    fun `una pregunta sale con el bearer, el contrato del backend y devuelve la respuesta con su advertencia`() =
        runTest(dispatcher) {
            server.enqueue(
                json(
                    200,
                    """{"statusCode":200,"message":"ok","data":{"answer":"Hola","disclaimer":"No sustituye al veterinario"}}"""
                )
            )

            val result = repository().ask("pet-1", "¿Qué le toca?", emptyList())

            result as AssistantResult.Answer
            assertEquals("Hola", result.answer)
            assertEquals("No sustituye al veterinario", result.disclaimer)
            val request = server.takeRequest()
            assertEquals("/api/v1/assistant/ask", request.path)
            assertEquals("Bearer acc-1", request.getHeader("Authorization"))
            val body = request.body.readUtf8()
            assertTrue(body, body.contains("\"petId\":\"pet-1\"") && body.contains("\"question\""))
            assertFalse("sin historial no se manda el campo", body.contains("history"))
        }

    @Test
    fun `el historial viaja con los roles que el backend espera`() = runTest(dispatcher) {
        server.enqueue(json(200, """{"statusCode":200,"message":"ok","data":{"answer":"a","disclaimer":"d"}}"""))

        repository().ask("p", "q", listOf(AssistantTurn(true, "hola"), AssistantTurn(false, "buenas")))

        val body = server.takeRequest().body.readUtf8()
        assertTrue(body, body.contains("\"role\":\"user\"") && body.contains("\"role\":\"assistant\""))
    }

    @Test
    fun `403 es sin consentimiento, 429 es limite diario y 503 o 500 es no disponible`() = runTest(dispatcher) {
        val expected = mapOf(
            403 to AssistantResult.NoConsent,
            429 to AssistantResult.DailyLimit,
            503 to AssistantResult.Unavailable,
            500 to AssistantResult.Unavailable
        )
        expected.forEach { (code, result) ->
            server.enqueue(json(code, """{"statusCode":$code,"message":"x"}"""))
            assertEquals(code.toString(), result, repository().ask("p", "q", emptyList()))
        }
    }

    @Test
    fun `sin red no sale ninguna peticion y el caso es sin conexion`() = runTest(dispatcher) {
        online = false

        val result = repository().ask("p", "q", emptyList())

        assertEquals(AssistantResult.Offline, result)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `el consentimiento se lee y se cambia contra el backend`() = runTest(dispatcher) {
        server.enqueue(json(200, """{"statusCode":200,"message":"ok","data":{"accepted":false,"updatedAtUtc":null}}"""))
        server.enqueue(
            json(
                200,
                """{"statusCode":200,"message":"ok","data":{"accepted":true,"updatedAtUtc":"2026-12-02T20:00:00Z"}}"""
            )
        )

        val repo = repository()
        val read = repo.getConsent() as AppResult.Success
        val changed = repo.setConsent(true) as AppResult.Success

        assertFalse(read.data.accepted)
        assertTrue(changed.data.accepted)
        assertEquals("/api/v1/assistant-consent/get", server.takeRequest().path)
        val update = server.takeRequest()
        assertEquals("PUT", update.method)
        assertEquals("""{"accepted":true}""", update.body.readUtf8())
    }

    @Test
    fun `sin red el consentimiento falla con red y no llama al servidor`() = runTest(dispatcher) {
        online = false
        val result = repository().getConsent()
        assertTrue(result is AppResult.Failure && result.error == AppError.Network)
        assertEquals(0, server.requestCount)
    }
}
