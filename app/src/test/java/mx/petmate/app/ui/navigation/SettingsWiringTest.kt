package mx.petmate.app.ui.navigation

import java.io.File
import java.lang.reflect.Modifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * `SettingsScreen` es alcanzable desde la app (spec 017, T-008).
 *
 * Estaba escrita, con sus 4 pruebas de interfaz en verde, y **nadie la llamaba**: una pantalla sin llamador
 * pasa todas sus pruebas y el usuario no la ve nunca. Una prueba instrumentada no sirve para esto (demostraria
 * que la pantalla se dibuja, no que alguien llega a ella), asi que se lee el codigo, que ademas impide que la
 * regresion vuelva.
 */
class SettingsWiringTest {

    private val navHost = File("src/main/java/mx/petmate/app/ui/navigation/PetMateNavHost.kt").readText()

    @Test
    fun `T-008 el grafo declara la ruta de ajustes y la pantalla tiene llamador`() {
        assertTrue("El grafo no declara composable(Route.SETTINGS).", navHost.contains("composable(Route.SETTINGS)"))
        assertTrue("Nadie llama a SettingsScreen(.", Regex("""\bSettingsScreen\(""").containsMatchIn(navHost))
    }

    @Test
    fun `T-008 hay un acceso a ajustes desde Perfil`() {
        // Sin un navigate(Route.SETTINGS) la ruta existe pero no hay por donde entrar.
        assertTrue(
            "Ningun boton navega a Route.SETTINGS.",
            Regex("""navigate\(\s*Route\.SETTINGS\s*\)""").containsMatchIn(navHost)
        )
        // Y que ese acceso sea la fila de Perfil: ProfileActions.onRemindersClick estaba sin cablear.
        assertTrue(
            "La fila de Avisos de Perfil sigue sin cablear.",
            Regex(
                """onRemindersClick\s*=\s*\{\s*navController\.navigate\(Route\.SETTINGS\)"""
            ).containsMatchIn(navHost)
        )
    }

    @Test
    fun `las rutas de Route no se repiten`() {
        // Dos rutas con el mismo texto harian que una pantalla abriera a otra sin que nada falle al compilar.
        val rutas = Route::class.java.declaredFields
            .filter { Modifier.isStatic(it.modifiers) && it.type == String::class.java }
            .onEach { it.isAccessible = true }
            .map { it.name to it.get(null) as String }
        assertTrue("No se leyo ninguna ruta de Route.", rutas.isNotEmpty())

        val repetidas = rutas.groupBy({ it.second }, { it.first }).filterValues { it.size > 1 }
        assertEquals("Rutas con el mismo texto: $repetidas", emptyMap<String, List<String>>(), repetidas)
    }
}
