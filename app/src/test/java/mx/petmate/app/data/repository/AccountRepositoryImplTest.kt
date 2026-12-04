package mx.petmate.app.data.repository

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mx.petmate.app.core.log.Logger
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.result.ValidationReason
import mx.petmate.app.data.remote.AccountApiService
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.util.testDispatcherProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit

/**
 * Baja de cuenta contra el contrato real del backend (spec 017, T-002).
 *
 * Los codigos que se simulan aqui salen de UsersController.DeleteMine y de las pruebas de
 * contrato del backend (AccountDeletionEndpointsTests), no de una suposicion:
 * 200 borra, 403 es contrasena incorrecta y 429 es el bloqueo por intentos.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AccountRepositoryImplTest {

    private lateinit var server: MockWebServer
    private lateinit var api: AccountApiService
    private lateinit var authApi: AuthApiService
    private val sessionStore: SessionStore = mockk(relaxed = true)
    private val authRepository: AuthRepository = mockk(relaxed = true)
    private val logger: Logger = mockk(relaxed = true)
    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = testDispatcherProvider(dispatcher)

    @Before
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
        api = retrofit.create(AccountApiService::class.java)
        authApi = retrofit.create(AuthApiService::class.java)
        every { sessionStore.readAccessToken() } returns ACCESS
        every { sessionStore.readRefreshToken() } returns REFRESH
    }

    @After
    fun tearDown() = server.shutdown()

    private fun repository(): AccountRepositoryImpl {
        val caller = AuthorizedCaller(authApi, sessionStore, authRepository)
        return AccountRepositoryImpl(api, caller, dispatchers, logger)
    }

    @Test
    fun `manda la contrasena al endpoint de baja y acepta el 200`() = runTest {
        server.enqueue(respuesta(200, "Cuenta eliminada."))

        val result = repository().deleteAccount(CONTRASENA)

        assertEquals(AppResult.Success(Unit), result)
        // La limpieza local NO es de este repositorio: la ordena DeleteAccountUseCase (RT-04).
        verify(exactly = 0) { authRepository.expireSession() }

        val peticion = server.takeRequest()
        assertEquals("DELETE", peticion.method)
        assertEquals("/api/v1/users/me/delete", peticion.path)
        assertEquals("Bearer $ACCESS", peticion.getHeader("Authorization"))
        // El esquema del backend trae additionalProperties:false y rechaza con 400 cualquier campo de sobra.
        assertEquals("""{"password":"$CONTRASENA"}""", peticion.body.readUtf8())
    }

    @Test
    fun `una contrasena incorrecta no borra nada y deja la sesion abierta`() = runTest {
        // El backend responde 403 a proposito, para que la app no lo confunda con una sesion vencida.
        server.enqueue(respuesta(403, "No se pudo confirmar la eliminacion de la cuenta."))

        val result = repository().deleteAccount("otra-contrasena-123")

        assertEquals(AppResult.Failure(AppError.Server(403)), result)
        verify(exactly = 0) { authRepository.expireSession() }
    }

    @Test
    fun `el bloqueo por intentos repetidos llega como 429`() = runTest {
        // Regla del backend: 5 intentos cada 15 minutos, contados antes de verificar la contrasena.
        server.enqueue(respuesta(429, "Demasiados intentos. Intenta mas tarde."))

        val result = repository().deleteAccount(CONTRASENA)

        assertEquals(AppResult.Failure(AppError.Server(429)), result)
        verify(exactly = 0) { authRepository.expireSession() }
    }

    @Test
    fun `una contrasena vacia se rechaza sin salir a la red`() = runTest {
        val result = repository().deleteAccount("   ")

        assertEquals(
            AppResult.Failure(AppError.Validation("password", ValidationReason.REQUIRED)),
            result
        )
        // No se gasta uno de los cinco intentos que permite el backend por un campo vacio.
        assertEquals(0, server.requestCount)
        verify(exactly = 0) { authRepository.expireSession() }
    }

    private fun respuesta(code: Int, message: String) = MockResponse()
        .setResponseCode(code)
        .setBody("""{"statusCode":$code,"message":"$message","data":null}""")

    private companion object {
        const val ACCESS = "acc-1"
        const val REFRESH = "ref-1"
        const val CONTRASENA = "contrasena-segura-123"
    }
}
