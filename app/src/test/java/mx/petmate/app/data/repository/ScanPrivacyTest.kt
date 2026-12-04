package mx.petmate.app.data.repository

import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.time.Clock
import mx.petmate.app.data.business.BusinessCache
import mx.petmate.app.data.cache.CachePolicy
import mx.petmate.app.data.moderation.ApprovingGateway
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.BusinessApiService
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.model.ScanFicha
import mx.petmate.app.domain.repository.AuthRepository
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit

/**
 * Privacidad del escaneo segun el tipo de negocio (spec 013, T-006, C-03 y C-04, riesgo critico G-01).
 *
 * Quien decide que ve cada negocio es el BACKEND: una tienda o una estetica reciben solo la ficha basica y las
 * alergias activas, y una veterinaria solo las categorias que el dueno autorizo. Eso queda anclado en su origen por
 * `Scan_with_a_valid_grant_returns_exactly_the_basic_ficha_and_logs_the_scan` (backend, MapAndAccessEndpointsTests),
 * que exige exactamente 7 campos aunque el dueno haya autorizado vacunas.
 *
 * Esta prueba es el otro extremo: con el doble respondiendo con la forma REAL de cada caso, lo que llega a la app
 * es lo que debe. Se inspecciona la ficha que devuelve el repositorio, no lo que se pinta. Los dos JSON replican el
 * formato del backend (las claves son las suyas), no una version simplificada.
 *
 * LIMITE A TENER PRESENTE: la app no filtra por tipo de negocio por su cuenta. Si el backend se equivocara y mandara
 * historial a una tienda, la app lo mostraria. La linea de defensa es el servidor, y por eso su prueba es la que no
 * puede quitarse.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ScanPrivacyTest {

    private lateinit var server: MockWebServer
    private lateinit var repository: BusinessRepositoryImpl
    private val sessionStore: SessionStore = mockk(relaxed = true)
    private val authRepository: AuthRepository = mockk(relaxed = true)
    private val dispatcher = UnconfinedTestDispatcher()
    private val dispatchers = object : DispatcherProvider {
        override val io = dispatcher
        override val default = dispatcher
        override val main = dispatcher
    }
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        val retrofit = Retrofit.Builder()
            .baseUrl(server.url("/api/v1/"))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        every { sessionStore.readAccessToken() } returns "acc-1"
        every { sessionStore.readRefreshToken() } returns "ref-1"
        val caller = AuthorizedCaller(retrofit.create(AuthApiService::class.java), sessionStore, authRepository)
        repository = BusinessRepositoryImpl(
            retrofit.create(BusinessApiService::class.java),
            caller,
            sessionStore,
            BusinessRepositoryDraftTest.FakeAffiliationDraftDao(),
            json,
            dispatchers,
            BusinessCache(CachePolicy(Clock.SYSTEM), Clock.SYSTEM),
            ApprovingGateway()
        )
    }

    @After
    fun tearDown() = server.shutdown()

    private fun responder(data: String) = server.enqueue(
        MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json")
            .setBody("""{"statusCode":200,"message":"ok","data":$data}""")
    )

    private suspend fun escanear(): ScanFicha = (repository.resolveScan("K7Q2M9XA") as AppResult.Success).data

    /** Lo que el backend manda a una tienda o estetica: exactamente la ficha basica (sin petId ni nada clinico). */
    private val comoParaTienda = """{"photoUrl":null,"name":"Firulais","species":"Perro","breed":"Mestizo",
        "ageYears":6,"ageMonths":2,"allergies":[{"name":"Pollo","kind":"Allergy","notes":"Urticaria"}]}"""

    /** Lo que manda a una veterinaria con todas las categorias autorizadas: ficha completa y petId. */
    private val comoParaVeterinaria = """{"petId":"p-1","photoUrl":null,"name":"Firulais","species":"Perro","breed":"Mestizo",
        "ageYears":6,"ageMonths":2,"allergies":[{"name":"Pollo","kind":"Allergy","notes":"Urticaria"}],
        "vaccines":[{"name":"Rabia","appliedOn":"2026-05-01","nextDoseOn":null,"batch":null,"appliedBy":null}],
        "dewormings":[{"product":"Drontal","type":"Internal","appliedOn":"2026-04-01","nextOn":null,"appliedBy":null}],
        "weights":[{"measuredOn":"2026-05-01","kilograms":12.4}],
        "consultations":[{"id":"c-1","consultedOn":"2026-05-02","businessName":"Vet Luna","reason":"Cojea",
            "diagnosis":"Esguince leve","medications":[]}]}"""

    @Test
    fun `una tienda o estetica recibe la ficha basica y NADA clinico`() = runTest(dispatcher) {
        responder(comoParaTienda)

        val ficha = escanear()

        // C-04: ni una de las cuatro listas clinicas, ni el identificador de la mascota.
        assertNull("Una tienda no recibe el id de la mascota.", ficha.petId)
        assertNull("Una tienda no recibe vacunas.", ficha.vaccines)
        assertNull("Una tienda no recibe desparasitaciones.", ficha.dewormings)
        assertNull("Una tienda no recibe pesos.", ficha.weights)
        assertNull("Una tienda no recibe consultas ni diagnosticos.", ficha.consultations)
    }

    @Test
    fun `una tienda o estetica SI recibe las alergias activas`() = runTest(dispatcher) {
        responder(comoParaTienda)

        val ficha = escanear()

        // Las alergias viajan siempre (G-02): quien atiende a la mascota en una estetica tiene que saber con que
        // shampoo o con que premio puede haber una reaccion, aunque no vea nada mas de su historial.
        assertEquals("Pollo", ficha.allergies.single().name)
        assertEquals("Firulais", ficha.name)
    }

    @Test
    fun `una veterinaria recibe el historial clinico autorizado`() = runTest(dispatcher) {
        responder(comoParaVeterinaria)

        val ficha = escanear()

        // C-03: lo contrario del caso anterior. Sin esto la prueba de arriba pasaria incluso si el mapeo descartara
        // siempre lo clinico, que seria un fallo al reves (la veterinaria no veria nada).
        assertEquals("p-1", ficha.petId)
        assertEquals("Rabia", ficha.vaccines!!.single().name)
        assertEquals("Drontal", ficha.dewormings!!.single().product)
        assertEquals(12.4, ficha.weights!!.single().kilograms, 0.0001)
        assertEquals("Esguince leve", ficha.consultations!!.single().diagnosis)
    }

    @Test
    fun `una veterinaria con una sola categoria autorizada no recibe las demas`() = runTest(dispatcher) {
        // El dueno autorizo solo vacunas: el backend manda las otras tres listas en null y la app no las inventa.
        responder(
            """{"petId":"p-1","photoUrl":null,"name":"Firulais","species":"Perro","breed":null,"ageYears":6,"ageMonths":2,
                "allergies":[],"vaccines":[{"name":"Rabia","appliedOn":"2026-05-01"}]}"""
        )

        val ficha = escanear()

        assertNotNull(ficha.vaccines)
        assertNull("No autorizo consultas.", ficha.consultations)
        assertNull("No autorizo pesos.", ficha.weights)
        assertNull("No autorizo desparasitaciones.", ficha.dewormings)
    }
}
