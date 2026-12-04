package mx.petmate.app.ui.identity

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.result.ValidationReason
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.VerificationApiService
import mx.petmate.app.data.repository.VerificationRepositoryImpl
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.domain.repository.VerificationRepository
import mx.petmate.app.domain.usecase.ResendCodeUseCase
import mx.petmate.app.domain.usecase.VerifyEmailUseCase
import mx.petmate.app.ui.identity.verification.VerificationViewModel
import mx.petmate.app.util.MainDispatcherRule
import mx.petmate.app.util.testDispatcherProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import retrofit2.Retrofit

/**
 * Verificacion de correo (spec 002, T-003 y T-013): contrato `pm-178` del backend (repositorio con servidor simulado),
 * casos de uso y pantalla. El temporizador y los limites son del servidor; aqui solo se traducen.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VerificationTest {

    @get:Rule
    val main = MainDispatcherRule()

    private lateinit var server: MockWebServer
    private lateinit var repository: VerificationRepositoryImpl
    private val authRepository: AuthRepository = mockk(relaxed = true)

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
        val store: SessionStore = mockk(relaxed = true)
        every { store.readAccessToken() } returns "acc-1"
        every { store.readRefreshToken() } returns "ref-1"
        val caller = AuthorizedCaller(retrofit.create(AuthApiService::class.java), store, authRepository)
        repository = VerificationRepositoryImpl(
            retrofit.create(VerificationApiService::class.java),
            caller,
            testDispatcherProvider(UnconfinedTestDispatcher())
        )
    }

    @After
    fun tearDown() = server.shutdown()

    private fun answer(code: Int) = MockResponse().setResponseCode(code)
        .setBody("""{"statusCode":$code,"message":"m","data":null}""")

    @Test
    fun `reenviar pega al endpoint con el token y sin cuerpo`() = runTest {
        server.enqueue(answer(200))

        assertEquals(AppResult.Success(Unit), repository.resend())

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/users/me/resend-verification", request.path)
        assertEquals("Bearer acc-1", request.getHeader("Authorization"))
    }

    @Test
    fun `verificar manda solo el campo code y acepta el 200`() = runTest {
        server.enqueue(answer(200))

        assertEquals(AppResult.Success(Unit), repository.verify("123456"))

        val request = server.takeRequest()
        assertEquals("/api/v1/users/me/verify-email", request.path)
        assertEquals("""{"code":"123456"}""", request.body.readUtf8())
    }

    @Test
    fun `un codigo incorrecto llega como 400 y no cierra la sesion`() = runTest {
        server.enqueue(answer(400))

        assertEquals(AppResult.Failure(AppError.Server(400)), repository.verify("000000"))
        verify(exactly = 0) { authRepository.expireSession() }
    }

    @Test
    fun `el limite del servidor llega como 429`() = runTest {
        server.enqueue(answer(429))

        assertEquals(AppResult.Failure(AppError.Server(429)), repository.resend())
    }

    private class Repo(var result: AppResult<Unit> = AppResult.Success(Unit)) : VerificationRepository {
        val verified = mutableListOf<String>()
        var resends = 0
        override suspend fun resend(): AppResult<Unit> {
            resends++
            return result
        }

        override suspend fun verify(code: String): AppResult<Unit> {
            verified += code
            return result
        }
    }

    @Test
    fun `un codigo mal formado no sale a la red`() = runTest {
        val fake = Repo()
        val useCase = VerifyEmailUseCase(fake)

        listOf("", "12345", "1234567", "12345a").forEach {
            assertEquals(
                AppResult.Failure(AppError.Validation("code", ValidationReason.REQUIRED)),
                useCase(it)
            )
        }
        assertTrue(fake.verified.isEmpty())
        assertEquals(AppResult.Success(Unit), useCase(" 123456 "))
        assertEquals(listOf("123456"), fake.verified)
    }

    private fun viewModel(fake: Repo) = VerificationViewModel(VerifyEmailUseCase(fake), ResendCodeUseCase(fake))

    @Test
    fun `solo acepta digitos y hasta seis`() = runTest {
        val vm = viewModel(Repo())

        vm.onCodeChanged("12a3 4567890")

        assertEquals("123456", vm.state.value.code)
    }

    @Test
    fun `un codigo correcto activa el estado verificado`() = runTest {
        val vm = viewModel(Repo())
        vm.onCodeChanged("123456")

        vm.onSubmit()
        advanceUntilIdle()

        assertTrue(vm.state.value.isVerified)
        assertFalse(vm.state.value.isSubmitting)
        assertNull(vm.state.value.error)
    }

    @Test
    fun `un codigo incorrecto o vencido no verifica y muestra el error`() = runTest {
        val vm = viewModel(Repo(AppResult.Failure(AppError.Server(400))))
        vm.onCodeChanged("123456")

        vm.onSubmit()
        advanceUntilIdle()

        assertFalse(vm.state.value.isVerified)
        assertNotNull(vm.state.value.error)
    }

    @Test
    fun `reenviar avisa que se envio y el limite del servidor se muestra`() = runTest {
        val fake = Repo()
        val vm = viewModel(fake)

        vm.onResend()
        advanceUntilIdle()
        assertTrue(vm.state.value.resent)
        assertEquals(1, fake.resends)

        fake.result = AppResult.Failure(AppError.Server(429))
        vm.onResend()
        advanceUntilIdle()
        assertFalse(vm.state.value.resent)
        assertNotNull(vm.state.value.error)
    }

    @Test
    fun `los demas errores tienen su propio mensaje`() = runTest {
        val fake = Repo(AppResult.Failure(AppError.Network))
        val vm = viewModel(fake)
        vm.onCodeChanged("123456")

        vm.onSubmit()
        advanceUntilIdle()
        val network = vm.state.value.error
        fake.result = AppResult.Failure(AppError.Unauthorized)
        vm.onSubmit()
        advanceUntilIdle()

        assertNotNull(network)
        assertNotNull(vm.state.value.error)
        assertTrue(network != vm.state.value.error)
    }

    @Test
    fun `una verificacion ya hecha o en curso no se repite`() = runTest {
        val fake = Repo()
        val vm = viewModel(fake)
        vm.onCodeChanged("123456")
        vm.onSubmit()
        advanceUntilIdle()

        vm.onSubmit()
        advanceUntilIdle()

        assertEquals(1, fake.verified.size)
    }
}
