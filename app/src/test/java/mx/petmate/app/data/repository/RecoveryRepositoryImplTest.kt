package mx.petmate.app.data.repository

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.util.testDispatcherProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit

/** `POST auth/forgot-password` contra el formato del backend (spec 002, T-004, Q-03 y Q-08). */
@OptIn(ExperimentalCoroutinesApi::class)
class RecoveryRepositoryImplTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: RecoveryRepositoryImpl
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val json = Json { ignoreUnknownKeys = true }
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/api/v1/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        repository =
            RecoveryRepositoryImpl(retrofit.create(AuthApiService::class.java), testDispatcherProvider(dispatcher))
    }

    @After
    fun tearDown() = server.shutdown()

    private fun respuesta(code: Int, body: String) = MockResponse().setResponseCode(code).setBody(body)

    @Test
    fun `manda solo el correo, sin token, y 200 es exito`() = runTest(dispatcher) {
        server.enqueue(respuesta(200, """{"statusCode":200,"message":"Si el correo esta registrado...","data":null}"""))

        val result = repository.requestReset("ana@correo.mx")

        assertEquals(AppResult.Success(Unit), result)
        val request = server.takeRequest()
        assertEquals("/api/v1/auth/forgot-password", request.path)
        assertEquals("""{"email":"ana@correo.mx"}""", request.body.readUtf8())
        assertNull(request.getHeader("Authorization"))
    }

    @Test
    fun `el mismo 200 es el de una cuenta que no existe`() = runTest(dispatcher) {
        val cuerpo = """{"statusCode":200,"message":"Si el correo esta registrado...","data":null}"""
        server.enqueue(respuesta(200, cuerpo))
        server.enqueue(respuesta(200, cuerpo))

        assertEquals(repository.requestReset("existe@correo.mx"), repository.requestReset("no-existe@correo.mx"))
    }

    @Test
    fun `429 por pasar de tres solicitudes llega como error de limite`() = runTest(dispatcher) {
        server.enqueue(respuesta(429, """{"statusCode":429,"message":"Demasiadas solicitudes","data":null}"""))

        val result = repository.requestReset("ana@correo.mx") as AppResult.Failure

        assertEquals(AppError.Server(429), result.error)
    }

    @Test
    fun `503 con el servidor caido es un error, no un exito silencioso`() = runTest(dispatcher) {
        server.enqueue(respuesta(503, """{"statusCode":503,"message":"No disponible","data":null}"""))

        val result = repository.requestReset("ana@correo.mx") as AppResult.Failure

        assertEquals(AppError.Server(503), result.error)
    }

    @Test
    fun `reset-password manda token y contrasena nueva, sin token de sesion`() = runTest(dispatcher) {
        server.enqueue(respuesta(200, """{"statusCode":200,"message":"ok","data":null}"""))

        val result = repository.resetPassword("TOKEN-ABC", "ClaveNueva2026x")

        assertEquals(AppResult.Success(Unit), result)
        val request = server.takeRequest()
        assertEquals("/api/v1/auth/reset-password", request.path)
        assertEquals("""{"token":"TOKEN-ABC","newPassword":"ClaveNueva2026x"}""", request.body.readUtf8())
        assertNull(request.getHeader("Authorization"))
    }

    @Test
    fun `reset-password con codigo vencido devuelve el 400 del servidor`() = runTest(dispatcher) {
        server.enqueue(
            respuesta(400, """{"statusCode":400,"message":"El enlace no es valido o ya vencio.","data":null}""")
        )

        val result = repository.resetPassword("VIEJO", "ClaveNueva2026x")

        assertEquals(400, ((result as AppResult.Failure).error as AppError.Server).code)
    }
}
