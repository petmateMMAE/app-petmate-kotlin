package mx.petmate.app.ui.identity

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mx.petmate.app.core.log.Logger
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.VerificationApiService
import mx.petmate.app.data.repository.AuthRepositoryImpl
import mx.petmate.app.data.repository.VerificationRepositoryImpl
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.model.LoginCredentials
import mx.petmate.app.domain.model.RegisterData
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.model.User
import mx.petmate.app.domain.push.DeviceRegistration
import mx.petmate.app.domain.usecase.LoginUseCase
import mx.petmate.app.domain.usecase.LogoutUseCase
import mx.petmate.app.domain.usecase.RegisterUseCase
import mx.petmate.app.domain.usecase.ResendCodeUseCase
import mx.petmate.app.domain.usecase.ValidateCredentialsUseCase
import mx.petmate.app.domain.usecase.VerifyEmailUseCase
import mx.petmate.app.util.testDispatcherProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit

/**
 * Recorrido completo de identidad con servidor simulado (spec 002, T-018): alta, verificacion de correo, cierre de
 * sesion, login y reinicio de la app. Usa los repositorios y casos de uso reales; solo el servidor y el
 * almacenamiento cifrado son dobles.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class IdentityEndToEndTest {

    private lateinit var server: MockWebServer
    private lateinit var retrofit: Retrofit
    private val dispatchers = testDispatcherProvider(UnconfinedTestDispatcher())
    private var savedUser: User? = null
    private var access: String? = null
    private var refresh: String? = null
    private val store: SessionStore = mockk(relaxed = true)
    private val devices: DeviceRegistration = mockk(relaxed = true)

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }
        retrofit = Retrofit.Builder()
            .baseUrl(server.url("/api/v1/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        every { store.save(any(), any(), any()) } answers {
            savedUser = firstArg()
            access = secondArg()
            refresh = thirdArg()
        }
        every { store.readUser() } answers { savedUser }
        every { store.readAccessToken() } answers { access }
        every { store.readRefreshToken() } answers { refresh }
        every { store.clear() } answers {
            savedUser = null
            access = null
            refresh = null
        }
    }

    @After
    fun tearDown() = server.shutdown()

    private fun auth() = AuthRepositoryImpl(
        retrofit.create(AuthApiService::class.java),
        store,
        dispatchers,
        mockk<Logger>(relaxed = true)
    )

    private fun session(token: String) = MockResponse().setResponseCode(200).setBody(
        """
        {"statusCode":200,"message":"ok","data":{
          "accessToken":"$token","tokenType":"Bearer","accessTokenExpiresAt":"2026-11-06T17:15:00Z",
          "refreshToken":"r-$token","refreshTokenExpiresAt":"2026-12-06T17:00:00Z",
          "user":{"id":"u-1","email":"ana@petmate.mx","role":"Owner","displayName":"Ana"}}}
        """.trimIndent()
    )

    private fun ok() = MockResponse().setResponseCode(200).setBody("""{"statusCode":200,"message":"ok","data":null}""")

    @Test
    fun `alta, verificacion, salida, login y reinicio`() = runTest {
        val authRepo = auth()
        val validate = ValidateCredentialsUseCase()

        // Alta: queda con sesion abierta.
        server.enqueue(session("a1").setResponseCode(201))
        val registered = RegisterUseCase(authRepo, validate, devices)(
            RegisterData("Ana", "ana@petmate.mx", "contrasena-segura-1", "contrasena-segura-1", true)
        )
        assertTrue(registered is AppResult.Success)
        assertTrue(authRepo.sessionState.first() is SessionState.SignedIn)

        // Verificacion con el token de la sesion: pide el codigo y lo confirma.
        val verification = VerificationRepositoryImpl(
            retrofit.create(VerificationApiService::class.java),
            AuthorizedCaller(retrofit.create(AuthApiService::class.java), store, authRepo),
            dispatchers
        )
        server.enqueue(ok())
        server.enqueue(ok())
        assertEquals(AppResult.Success(Unit), ResendCodeUseCase(verification)())
        assertEquals(AppResult.Success(Unit), VerifyEmailUseCase(verification)("123456"))
        server.takeRequest()
        assertEquals("/api/v1/users/me/resend-verification", server.takeRequest().path)
        assertEquals("/api/v1/users/me/verify-email", server.takeRequest().path)

        // Salida: la sesion y los tokens locales desaparecen.
        server.enqueue(ok())
        LogoutUseCase(authRepo, devices)()
        assertEquals(SessionState.SignedOut, authRepo.sessionState.first())
        assertNull(access)

        // Login y reinicio: una instancia nueva restaura la sesion guardada.
        server.enqueue(session("a2"))
        val login = LoginUseCase(authRepo, validate, devices)(LoginCredentials("ana@petmate.mx", "contrasena-segura-1"))
        assertTrue(login is AppResult.Success)
        val restarted = auth()
        restarted.restoreSession()
        assertTrue(restarted.sessionState.first() is SessionState.SignedIn)
    }
}
