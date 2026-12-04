package mx.petmate.app.ui.home

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import java.io.File
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mx.petmate.app.core.time.Clock
import mx.petmate.app.data.business.BusinessCache
import mx.petmate.app.data.cache.CachePolicy
import mx.petmate.app.data.local.dao.AffiliationDraftDao
import mx.petmate.app.data.moderation.ApprovingGateway
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.BusinessApiService
import mx.petmate.app.data.remote.dto.ApiResponse
import mx.petmate.app.data.remote.dto.NearbyBusinessDto
import mx.petmate.app.data.remote.dto.PagedDto
import mx.petmate.app.data.remote.dto.PublicBusinessDto
import mx.petmate.app.data.repository.BusinessRepositoryImpl
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.model.Pet
import mx.petmate.app.domain.model.PetSex
import mx.petmate.app.domain.model.PetSpecies
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.usecase.ReviewDateClass
import mx.petmate.app.ui.map.BusinessType
import mx.petmate.app.ui.map.MapMarker
import mx.petmate.app.ui.map.MapViewModel
import mx.petmate.app.ui.map.MarkerKind
import mx.petmate.app.ui.map.select
import mx.petmate.app.ui.map.toMarkers
import mx.petmate.app.ui.pets.NextEvent
import mx.petmate.app.ui.pets.PetSummary
import mx.petmate.app.util.AuthRepositoryFalso
import mx.petmate.app.util.MainDispatcherRule
import mx.petmate.app.util.testDispatcherProvider
import mx.petmate.app.util.usuarioFalso
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Matriz de pruebas del mapa y el inicio (spec 010, T-013, C-01 a C-13).
 *
 * Cada prueba es un escenario de la matriz y recorre las clases **reales** de punta a punta:
 * `MapViewModel` + `BusinessRepositoryImpl` + `BusinessCache`, con solo la API de red simulada.
 * Los casos de interfaz (dibujo, deslizar, tocar) no caben en JVM: viven en `androidTest`
 * (`MapContentTest`, `MapCarouselTest`, `NextHealthCardUiTest`) y aquí solo se cita cuál cubre qué.
 *
 * | Escenario | Criterio | Aquí | Interfaz |
 * |---|---|---|---|
 * | arranque en el mapa | C-01 | `el arranque del dueno es el mapa` | `SessionGateTest` |
 * | marcadores por tipo | C-02 | `cada tipo...` | `MapContentTest` |
 * | filtros | C-03 | `apagar un tipo...` | `MapContentTest` |
 * | carrusel sincronizado | C-04, C-05 | `una sola seleccion...` | `MapCarouselTest` |
 * | tarjeta de salud, 3 fechas | C-06, C-07 | `la tarjeta de salud...` | `NextHealthCardUiTest` |
 * | ubicación denegada | C-08 | `con la ubicacion denegada...` | `MapContentTest` |
 * | caché sin red | C-10 | `sin red y con cache...` | `MapContentTest` |
 * | caché vacía | C-11 | `sin red y sin cache...` | `MapContentTest` |
 * | demo sin escrituras | C-12 | `el demo no toca...` | — |
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HomeMatrixTest {

    @get:Rule
    val mainDispatcher = MainDispatcherRule(StandardTestDispatcher())

    private var ahora = 1_000_000L
    private val clock = Clock { ahora }
    private val auth = AuthRepositoryFalso()
    private val api = mockk<BusinessApiService>()

    private fun nearby(vararg negocios: Pair<String, String>) = ApiResponse(
        statusCode = 200,
        data = PagedDto(
            items = negocios.map { (id, type) ->
                NearbyBusinessDto(id = id, name = "Negocio $id", type = type, isOpenNow = true, distanceMeters = 100.0)
            }
        )
    )

    private fun perfil(id: String, type: String) = ApiResponse(
        statusCode = 200,
        data = PublicBusinessDto(id = id, name = "Negocio $id", type = type, latitude = 20.05, longitude = -99.34)
    )

    private fun directorioDeTresTipos() {
        coEvery { api.getNearby(any(), any(), any(), any()) } returns
            nearby("v" to "Veterinary", "s" to "Store", "g" to "Grooming")
        coEvery { api.getPublicBusiness("v") } returns perfil("v", "Veterinary")
        coEvery { api.getPublicBusiness("s") } returns perfil("s", "Store")
        coEvery { api.getPublicBusiness("g") } returns perfil("g", "Grooming")
    }

    private fun sinRed() {
        coEvery { api.getNearby(any(), any(), any(), any()) } throws IOException("sin red")
    }

    private fun viewModel(): MapViewModel {
        val dispatchers = testDispatcherProvider(mainDispatcher.dispatcher)
        val repository = BusinessRepositoryImpl(
            api = api,
            caller = mockk<AuthorizedCaller>(),
            sessionStore = mockk<SessionStore>(relaxed = true),
            draftDao = mockk<AffiliationDraftDao>(relaxed = true),
            json = Json { ignoreUnknownKeys = true },
            dispatchers = dispatchers,
            cache = cache,
            moderation = ApprovingGateway()
        )
        return MapViewModel(repository, auth)
    }

    private val cache = BusinessCache(CachePolicy(clock), clock)

    private fun conSesion(): MapViewModel {
        auth.emitir(SessionState.SignedIn(usuarioFalso()))
        return viewModel()
    }

    // ---- C-01: arranque en el mapa ----

    @Test
    fun `el arranque del dueno es el mapa`() {
        val grafo = File("src/main/java/mx/petmate/app/ui/navigation/PetMateNavHost.kt").readText()

        assertTrue(
            "El grafo del dueno debe arrancar en Route.Map (C-01)",
            grafo.contains("navigation<Route.MainGraph>(startDestination = Route.Map)")
        )
    }

    // ---- C-02: marcadores por tipo ----

    @Test
    fun `cada tipo del backend llega al mapa con su marcador`() = runTest(mainDispatcher.dispatcher) {
        directorioDeTresTipos()
        val vm = conSesion()
        advanceUntilIdle()

        val tipos = vm.state.value.businesses.associate { it.id to it.type }
        assertEquals(mapOf("v" to BusinessType.Vet, "s" to BusinessType.Shop, "g" to BusinessType.Spa), tipos)
        val marcadores = vm.state.value.businesses.toMarkers().associate { it.id to it.kind }
        assertEquals(mapOf("v" to MarkerKind.Vet, "s" to MarkerKind.Shop, "g" to MarkerKind.Spa), marcadores)
    }

    // ---- C-03: filtros ----

    @Test
    fun `apagar un tipo deja solo los marcadores de los otros`() = runTest(mainDispatcher.dispatcher) {
        directorioDeTresTipos()
        val vm = conSesion()
        advanceUntilIdle()

        vm.onTypeToggle(BusinessType.Shop)

        val visibles = vm.state.value.visibleBusinesses.map { it.id }
        assertEquals(listOf("v", "g"), visibles)
        assertEquals(listOf("v", "g"), vm.state.value.visibleBusinesses.toMarkers().map(MapMarker::id))
    }

    // ---- C-04 y C-05: una sola selección entre marcador y carrusel ----

    @Test
    fun `una sola seleccion sirve al marcador y al carrusel en los dos sentidos`() =
        runTest(mainDispatcher.dispatcher) {
            directorioDeTresTipos()
            val vm = conSesion()
            advanceUntilIdle()

            vm.onBusinessClick("s") // marcador -> carrusel
            assertEquals("s", vm.state.value.selectedBusiness?.id)
            vm.onBusinessClick("g") // carrusel -> marcador (el carrusel escribe por la misma funcion)
            assertEquals("g", vm.state.value.selectedBusiness?.id)

            val resaltados = vm.state.value.visibleBusinesses.toMarkers(vm.state.value.selectedBusinessId)
                .filter { it.isSelected }.map { it.id }
            assertEquals("solo el elegido esta resaltado", listOf("g"), resaltados)
            assertEquals("g", vm.state.value.select("g").selectedBusinessId)
        }

    // ---- C-06 y C-07: tarjeta de salud con tres fechas ----

    @Test
    fun `la tarjeta de salud elige la dosis mas cercana y pinta rojo, amarillo y neutro`() {
        val hoy = "2026-12-03"
        fun mascota(id: String, fecha: String) = PetSummary(
            pet = Pet(id, "Mascota $id", PetSpecies.Dog, "Criollo", "2022-03-01", PetSex.Female),
            next = NextEvent(true, "Rabia", fecha),
            activeAllergies = 0
        )

        val rojo = nearestHealthEvent(listOf(mascota("a", "2026-12-06"), mascota("z", "2027-03-01")), hoy)
        val amarillo = nearestHealthEvent(listOf(mascota("b", "2026-12-17")), hoy)
        val neutro = nearestHealthEvent(listOf(mascota("c", "2026-12-18")), hoy)

        assertEquals("a", rojo?.pet?.id)
        assertEquals(ReviewDateClass.Urgent, rojo?.level) // 3 dias
        assertEquals(ReviewDateClass.Soon, amarillo?.level) // 14 dias
        assertEquals(ReviewDateClass.Normal, neutro?.level) // 15 dias
    }

    // ---- C-08: ubicación denegada ----

    @Test
    fun `con la ubicacion denegada el mapa conserva el centro por defecto y la lista`() =
        runTest(mainDispatcher.dispatcher) {
            directorioDeTresTipos()
            val vm = conSesion()
            advanceUntilIdle()

            vm.onLocation(null, null)

            assertFalse(vm.state.value.isLocationAvailable)
            assertEquals(MapViewModel.DEFAULT_CENTER, vm.center.value)
            assertEquals(3, vm.state.value.visibleBusinesses.size)
        }

    // ---- C-10: caché sin red ----

    @Test
    fun `sin red y con cache el mapa muestra lo ultimo visto marcado como desactualizado`() =
        runTest(mainDispatcher.dispatcher) {
            directorioDeTresTipos()
            conSesion()
            advanceUntilIdle()

            ahora += 5 * 60_000L // la cache vence
            sinRed()
            val vm = viewModel() // otra apertura del mapa, ya sin conexion
            advanceUntilIdle()

            assertTrue(vm.state.value.isStale)
            assertEquals(3, vm.state.value.visibleBusinesses.size)
            assertNull("con copia no hay pantalla de error", vm.state.value.error)
        }

    // ---- C-11: caché vacía ----

    @Test
    fun `sin red y sin cache hay error con reintento y no una pantalla en blanco`() =
        runTest(mainDispatcher.dispatcher) {
            sinRed()
            val vm = conSesion()
            advanceUntilIdle()

            assertNotNull(vm.state.value.error)
            assertFalse(vm.state.value.isLoading)

            directorioDeTresTipos()
            vm.retry()
            advanceUntilIdle()

            assertNull(vm.state.value.error)
            assertEquals(3, vm.state.value.visibleBusinesses.size)
        }

    // ---- C-12: demo sin escrituras (y sin lecturas del directorio) ----

    @Test
    fun `el demo no toca el backend aunque se toque todo en el mapa`() = runTest(mainDispatcher.dispatcher) {
        auth.emitir(SessionState.Guest)
        val vm = viewModel()
        advanceUntilIdle()
        assertTrue("el demo pinta negocios de ejemplo", vm.state.value.businesses.isNotEmpty())

        vm.onBusinessClick(vm.state.value.businesses.first().id)
        vm.onTypeToggle(BusinessType.Spa)
        vm.onLocation(20.0, -99.0)
        vm.onNearMeClick()
        vm.retry()
        advanceUntilIdle()

        coVerify(exactly = 0) { api.getNearby(any(), any(), any(), any()) }
        coVerify(exactly = 0) { api.getPublicBusiness(any()) }
    }
}
