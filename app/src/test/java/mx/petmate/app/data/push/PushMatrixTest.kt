package mx.petmate.app.data.push

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import mx.petmate.app.core.log.Logger
import mx.petmate.app.domain.push.NotificationCategory
import mx.petmate.app.ui.navigation.Route
import mx.petmate.app.ui.navigation.routeForLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Matriz de notificaciones (spec 006, T-010, C-01 a C-11): una sola suite cubre cada categoria, preferencia
 * apagada, payload invalido, duplicado y enlace. El "doble de FCM" es el mapa de datos que entrega
 * `FirebaseMessagingService`: el router recibe exactamente ese `Map<String, String>`.
 *
 * El permiso denegado del sistema no pasa por el router: lo cubre `NotificationFallbackTest` (instrumentada).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PushMatrixTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val logger: Logger = mockk(relaxed = true)

    private fun <T> withRouter(block: suspend (PushMessageRouter, NotificationPreferencesStore) -> T) =
        runTest(UnconfinedTestDispatcher()) {
            val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + Job())
            val store = NotificationPreferencesStore(
                PreferenceDataStoreFactory.create(
                    scope = scope,
                    produceFile = { folder.newFolder().resolve("prefs.preferences_pb") }
                )
            )
            try {
                block(PushMessageRouter(store, logger), store)
            } finally {
                scope.cancel()
            }
        }

    private fun payload(category: String?, targetId: String? = null, eventKey: String? = null) = buildMap {
        category?.let { put(NotificationPresenter.KEY_CATEGORY, it) }
        targetId?.let { put(NotificationPresenter.KEY_TARGET_ID, it) }
        eventKey?.let { put(NotificationPresenter.KEY_EVENT_KEY, it) }
    }

    @Test
    fun `cada categoria encendida se muestra con su identificador`() = withRouter { router, store ->
        for (category in NotificationCategory.entries) {
            store.set(category, true)

            val route = router.route(payload(category.key, targetId = "id-${category.key}"))

            val show = route as PushRoute.Show
            assertEquals(category, show.notification.category)
            assertEquals("id-${category.key}", show.notification.targetId)
        }
    }

    @Test
    fun `cada categoria que se puede apagar se calla y seguridad no`() = withRouter { router, store ->
        for (category in NotificationCategory.entries) {
            store.set(category, false)

            val route = router.route(payload(category.key))

            if (category == NotificationCategory.Security) {
                assertTrue("seguridad nunca se calla", route is PushRoute.Show)
            } else {
                assertEquals(PushRoute.Ignore(IgnoreReason.CategoryDisabled), route)
            }
        }
    }

    @Test
    fun `un payload invalido nunca se muestra`() = withRouter { router, _ ->
        val invalid = listOf(
            payload(null),
            payload(""),
            payload("   "),
            payload("cumpleanos-del-perro"),
            payload("HEALTH_DROP_TABLE"),
            emptyMap()
        )

        for (message in invalid) {
            assertFalse("no debe mostrarse: $message", router.route(message) is PushRoute.Show)
        }
    }

    @Test
    fun `el duplicado de cada categoria se ignora y uno distinto se muestra`() = withRouter { router, store ->
        for (category in NotificationCategory.entries) {
            store.set(category, true)

            val first = router.route(payload(category.key, eventKey = "e-${category.key}"))
            val again = router.route(payload(category.key, eventKey = "e-${category.key}"))
            val other = router.route(payload(category.key, eventKey = "otro-${category.key}"))

            assertTrue(first is PushRoute.Show)
            assertEquals(PushRoute.Ignore(IgnoreReason.AlreadyShown), again)
            assertTrue(other is PushRoute.Show)
        }
    }

    @Test
    fun `el enlace de cada seccion lleva a su pantalla y lo raro al mapa`() {
        assertEquals(Route.Carnet("p-1"), routeForLink("petmate://pet/p-1"))
        assertEquals(Route.Chat("c-9"), routeForLink("petmate://chat/c-9"))
        assertEquals(Route.Consultation("k1"), routeForLink("petmate://followup/k1"))
        assertEquals(Route.Map, routeForLink("petmate://pet/../settings"))
        assertEquals(Route.Map, routeForLink("petmate://otra/1"))
    }
}
