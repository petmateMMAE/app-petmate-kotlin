package mx.petmate.app.ui.navigation

import java.io.File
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
        assertTrue("El grafo no declara composable<Route.Settings>.", navHost.contains("composable<Route.Settings>"))
        assertTrue("Nadie llama a SettingsScreen(.", Regex("""\bSettingsScreen\(""").containsMatchIn(navHost))
    }

    @Test
    fun `T-008 hay un acceso a ajustes desde Perfil`() {
        // Sin un navigate(Route.Settings) la ruta existe pero no hay por donde entrar.
        assertTrue(
            "Ningun boton navega a Route.Settings.",
            Regex("""navigate\(\s*Route\.Settings\s*\)""").containsMatchIn(navHost)
        )
        // Y que ese acceso sea la fila de Perfil: ProfileActions.onRemindersClick estaba sin cablear.
        assertTrue(
            "La fila de Avisos de Perfil sigue sin cablear.",
            Regex(
                """onRemindersClick\s*=\s*\{\s*navController\.navigate\(Route\.Settings\)"""
            ).containsMatchIn(navHost)
        )
    }
}
