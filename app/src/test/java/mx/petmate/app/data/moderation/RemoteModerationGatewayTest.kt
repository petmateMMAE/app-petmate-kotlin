package mx.petmate.app.data.moderation

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.ModerationApiService
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.repository.AuthRepository
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit

/** Moderacion de texto contra el formato real del backend (`moderation/check-text`), spec 004 T-002. */
class RemoteModerationGatewayTest {

    private lateinit var server: MockWebServer
    private lateinit var gateway: RemoteModerationGateway
    private val sessionStore: SessionStore = mockk(relaxed = true)
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/api/v1/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        every { sessionStore.readAccessToken() } returns "acc-1"
        every { sessionStore.readRefreshToken() } returns "ref-1"
        val authRepository = mockk<AuthRepository>(relaxed = true)
        val caller = AuthorizedCaller(retrofit.create(AuthApiService::class.java), sessionStore, authRepository)
        gateway = RemoteModerationGateway(retrofit.create(ModerationApiService::class.java), caller)
    }

    @After
    fun tearDown() = server.shutdown()

    private fun ok(approved: Boolean) = MockResponse().setHeader("Content-Type", "application/json")
        .setBody("""{"statusCode":200,"message":"Texto revisado correctamente.","data":{"approved":$approved}}""")

    @Test
    fun `texto aprobado manda solo el texto con el token y devuelve Approved`() = runTest {
        server.enqueue(ok(true))

        val verdict = gateway.moderateText("Mi perro es carinoso")

        val request = server.takeRequest()
        assertEquals("/api/v1/moderation/check-text", request.path)
        assertEquals("Bearer acc-1", request.getHeader("Authorization"))
        assertEquals("""{"text":"Mi perro es carinoso"}""", request.body.readUtf8())
        assertEquals(ModerationVerdict.Approved, verdict)
    }

    @Test
    fun `texto no aceptable es Rejected sin revelar categoria`() = runTest {
        server.enqueue(ok(false))

        assertEquals(ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed), gateway.moderateText("x"))
    }

    @Test
    fun `503 con la moderacion apagada, 400 o respuesta vacia son NotValidated y no aprueban`() = runTest {
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"statusCode":503,"message":"no","data":null}"""))
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"statusCode":400,"message":"no","data":null}"""))
        server.enqueue(ok(true).setBody("""{"statusCode":200,"message":"ok","data":null}"""))

        repeat(3) { assertEquals(ModerationVerdict.NotValidated, gateway.moderateText("hola")) }
    }

    @Test
    fun `imagen y video siguen sin validar hasta que el backend los modere y no hacen peticiones`() = runTest {
        assertEquals(ModerationVerdict.NotValidated, gateway.moderateImage(byteArrayOf(1), "image/jpeg"))
        assertEquals(ModerationVerdict.NotValidated, gateway.moderateVideo(byteArrayOf(1), "video/mp4"))
        assertEquals(0, server.requestCount)
    }
}
