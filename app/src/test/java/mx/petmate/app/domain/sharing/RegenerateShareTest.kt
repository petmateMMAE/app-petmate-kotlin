package mx.petmate.app.domain.sharing

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.PetsApiService
import mx.petmate.app.data.repository.PetRepositoryImpl
import mx.petmate.app.data.session.SessionStore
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

/**
 * Regeneracion del QR (spec 009, T-007, C-05).
 *
 * QUIEN INVALIDA EL QR VIEJO ES EL SERVIDOR, y alli esta anclado: `Regenerate_qr_replaces_token_and_code_and_the_old_
 * ones_stop_being_current` (PetEndpointsTests) y, en el escaneo, el codigo viejo responde 404 y el permiso viejo 403
 * (MapAndAccessEndpointsTests). `Pet.RegenerateQr` hace `Qr = PetQr.Generate()`: REEMPLAZA el valor, no conviven dos.
 * Por eso solo hay un QR vigente por mascota (el "maximo" de la spec es 1), y por eso no se escribio un
 * `RegenerateShareUseCase`: seria un envoltorio sin comportamiento propio, y el `ViewModel` ya ignora el segundo toque.
 *
 * Lo que SI le toca a la app, y esta prueba comprueba:
 *  - que dos regeneraciones seguidas entreguen cada una el token NUEVO, sin reutilizar uno viejo;
 *  - que un fallo no devuelva un QR (quedaria vivo en pantalla un codigo que el servidor ya mato);
 *  - que el QR nunca se guarde en el telefono: si se cacheara, el token viejo seguiria ahi despues de regenerar.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RegenerateShareTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: PetRepositoryImpl
    private val sessionStore: SessionStore = mockk(relaxed = true)
    private val authRepository: AuthRepository = mockk(relaxed = true)
    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val io = dispatcher
        override val default = dispatcher
        override val main = dispatcher
    }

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
        every { sessionStore.readAccessToken() } returns "acc-1"
        every { sessionStore.readRefreshToken() } returns "ref-1"
        val caller = AuthorizedCaller(retrofit.create(AuthApiService::class.java), sessionStore, authRepository)
        repository = PetRepositoryImpl(retrofit.create(PetsApiService::class.java), caller, dispatchers)
    }

    @After
    fun tearDown() = server.shutdown()

    private fun responder(code: Int, data: String) = server.enqueue(
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json")
            .setBody("""{"statusCode":$code,"message":"ok","data":$data}""")
    )

    private fun qrJson(token: String, code: String) = """{"petId":"p-1","qrToken":"$token","qrCode":"$code"}"""

    @Test
    fun `dos regeneraciones seguidas entregan cada una un token nuevo`() = runTest(dispatcher) {
        responder(200, qrJson("tok-original", "PM000001"))
        responder(200, qrJson("tok-segundo", "PM000002"))
        responder(200, qrJson("tok-tercero", "PM000003"))

        val original = (repository.getQr("p-1") as AppResult.Success).data
        val primera = (repository.regenerateQr("p-1") as AppResult.Success).data
        val segunda = (repository.regenerateQr("p-1") as AppResult.Success).data

        // Cada emision reemplaza a la anterior: ninguno de los tres coincide con otro.
        assertEquals(3, setOf(original.token, primera.token, segunda.token).size)
        assertEquals(3, setOf(original.shortCode, primera.shortCode, segunda.shortCode).size)
        // Y son exactamente tres peticiones: la app no reintenta por su cuenta, que rotaria el QR una vez de mas
        // y dejaria muerto el que acaba de mostrar.
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `cada regeneracion es un POST a la ruta de la mascota`() = runTest(dispatcher) {
        responder(200, qrJson("tok-1", "PM000001"))
        responder(200, qrJson("tok-2", "PM000002"))

        repository.regenerateQr("p-1")
        repository.regenerateQr("p-1")

        repeat(2) {
            val peticion = server.takeRequest()
            assertEquals("POST", peticion.method)
            assertEquals("/api/v1/pets/regenerate-qr/p-1", peticion.path)
        }
    }

    @Test
    fun `si la regeneracion falla no se devuelve ningun QR`() = runTest(dispatcher) {
        server.enqueue(
            MockResponse().setResponseCode(
                500
            ).setHeader(
                "Content-Type",
                "application/json"
            ).setBody("""{"statusCode":500,"message":"error","data":null}""")
        )

        val resultado = repository.regenerateQr("p-1")

        // Devolver el QR de antes mostraria en pantalla un codigo que quiza el servidor ya invalido a medias.
        assertTrue("Un fallo debe ser un fallo, no un QR.", resultado is AppResult.Failure)
    }

    @Test
    fun `el QR nunca se guarda en el telefono`() {
        // Regla de privacidad leida del codigo: ni una columna ni una entidad de Room guarda el token o el codigo.
        // Si alguna vez se cacheara, regenerar dejaria el token viejo en disco y la proxima lectura offline lo
        // mostraria como vigente. Hoy `getQr` y `regenerateQr` van directo al servidor.
        val carpeta = File("src/main/java/mx/petmate/app/data/local")
        assertTrue("No se encontro data/local en ${carpeta.absolutePath}", carpeta.isDirectory)

        val ofensores = carpeta.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { archivo ->
                val texto = archivo.readText()
                listOf("qrToken", "qrCode", "shortCode").any { texto.contains(it) }
            }
            .map { it.name }
            .toList()

        assertTrue("El QR no puede persistirse. Aparece en: $ofensores", ofensores.isEmpty())
    }
}
