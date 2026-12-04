package mx.petmate.app.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

/** Enlaces petmate:// (spec 006, T-006): solo ids simples; lo desconocido abre el mapa. */
class PushDeepLinksTest {

    @Test
    fun `cada seccion conocida abre su pantalla con el id`() {
        assertEquals(Route.Carnet("p-1"), routeForLink("petmate://pet/p-1"))
        assertEquals(Route.Chat("c-9"), routeForLink("petmate://chat/c-9"))
        assertEquals(Route.Consultation("k1"), routeForLink("petmate://followup/k1"))
        assertEquals(Route.Map, routeForLink("petmate://map"))
    }

    @Test
    fun `una seccion desconocida o sin id abre el mapa`() {
        assertEquals(Route.Map, routeForLink("petmate://otra/1"))
        assertEquals(Route.Map, routeForLink("petmate://pet"))
        assertEquals(Route.Map, routeForLink("petmate://pet/"))
    }

    @Test
    fun `un id con caracteres peligrosos no llega a la ruta`() {
        assertEquals(Route.Map, routeForLink("petmate://pet/../settings"))
        assertEquals(Route.Map, routeForLink("petmate://pet/a b"))
        assertEquals(Route.Map, routeForLink("petmate://pet/" + "x".repeat(65)))
        assertEquals(Route.Map, routeForLink("https://pet/p-1"))
    }
}
