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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit

/** Moderacion contra el formato real del backend (`check-text` y `check-image`), spec 004 T-002. */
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
    fun `una imagen se manda como multipart en el campo file`() = runTest {
        server.enqueue(ok(true))

        val verdict = gateway.moderateImage(byteArrayOf(1, 2, 3), "image/jpeg")

        val request = server.takeRequest()
        assertEquals("/api/v1/moderation/check-image", request.path)
        assertEquals("Bearer acc-1", request.getHeader("Authorization"))
        assertTrue(request.body.readUtf8().contains("name=\"file\""))
        assertEquals(ModerationVerdict.Approved, verdict)
    }

    @Test
    fun `una imagen rechazada o sin servicio no se aprueba`() = runTest {
        server.enqueue(ok(false))
        server.enqueue(MockResponse().setResponseCode(503).setBody("""{"statusCode":503,"message":"no","data":null}"""))

        assertEquals(
            ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed),
            gateway.moderateImage(byteArrayOf(1), "image/jpeg")
        )
        assertEquals(ModerationVerdict.NotValidated, gateway.moderateImage(byteArrayOf(1), "image/jpeg"))
    }

    @Test
    fun `mas de 4 MB no se manda y el video sigue sin validar`() = runTest {
        assertEquals(
            ModerationVerdict.Rejected(ModerationRejection.FileTooLarge),
            gateway.moderateImage(ByteArray(4 * 1024 * 1024 + 1), "image/jpeg")
        )
        assertEquals(ModerationVerdict.NotValidated, gateway.moderateVideo(byteArrayOf(1), "video/mp4"))
        assertEquals(0, server.requestCount)
    }
}
