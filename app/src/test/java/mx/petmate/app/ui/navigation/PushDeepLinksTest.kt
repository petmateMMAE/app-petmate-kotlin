package mx.petmate.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/** Enlaces petmate:// (spec 006, T-006): solo ids simples; lo desconocido abre el mapa. */
class PushDeepLinksTest {

    @Test
    fun `cada seccion conocida abre su pantalla con el id`() {
        assertEquals(Route.carnet("p-1"), routeForLink("petmate://pet/p-1"))
        assertEquals(Route.chat("c-9"), routeForLink("petmate://chat/c-9"))
        assertEquals(Route.consultation("k1"), routeForLink("petmate://followup/k1"))
        assertEquals(Route.MAP, routeForLink("petmate://map"))
    }

    @Test
    fun `una seccion desconocida o sin id abre el mapa`() {
        assertEquals(Route.MAP, routeForLink("petmate://otra/1"))
        assertEquals(Route.MAP, routeForLink("petmate://pet"))
        assertEquals(Route.MAP, routeForLink("petmate://pet/"))
    }

    @Test
    fun `un id con caracteres peligrosos no llega a la ruta`() {
        assertEquals(Route.MAP, routeForLink("petmate://pet/../settings"))
        assertEquals(Route.MAP, routeForLink("petmate://pet/a b"))
        assertEquals(Route.MAP, routeForLink("petmate://pet/" + "x".repeat(65)))
        assertEquals(Route.MAP, routeForLink("https://pet/p-1"))
    }
}
