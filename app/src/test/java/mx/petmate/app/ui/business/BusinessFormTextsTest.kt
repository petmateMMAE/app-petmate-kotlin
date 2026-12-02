package mx.petmate.app.ui.business

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Los textos de `BusinessDataForm` salen de `strings.xml` (spec 011, T-010).
 *
 * Estaban escritos a mano en el Composable, y la prueba de interfaz solo demuestra que hoy se ven: no impide
 * que manana alguien escriba otra etiqueta a mano. Esta lee el codigo, asi que la regresion falla sola.
 */
class BusinessFormTextsTest {

    private val pantalla = File("src/main/java/mx/petmate/app/ui/business/AffiliateScreens.kt").readText()
    private val estilos = File("src/main/java/mx/petmate/app/ui/business/BusinessComponents.kt").readText()
    private val strings = File("src/main/res/values/strings.xml").readText()

    /** El cuerpo de `BusinessDataForm`: de su firma hasta el siguiente Composable. */
    private val formulario: String = pantalla
        .substringAfter("fun BusinessDataForm(")
        .substringBefore("private fun KindOption")

    @Test
    fun `T-010 BusinessDataForm no tiene texto visible escrito a mano`() {
        // Texto de persona: empieza con mayuscula o con signo de apertura. Quedan fuera las llaves del mapa de
        // errores ("name", "hours") y los ejemplos de hora ("09:00"), que no son redaccion.
        val literales = Regex("\"[A-ZÁÉÍÓÚÑ¿¡][^\"\$]{2,}\"").findAll(formulario).map { it.value }.toList()

        assertTrue(
            "Texto a mano en BusinessDataForm; muevelo a strings.xml: $literales",
            literales.isEmpty(),
        )
    }

    @Test
    fun `T-010 los nombres de tipo salen de recursos y no de KindStyle`() {
        val estilo = estilos.substringAfter("fun BusinessKind.style()").substringBefore("@Composable")
        val literales = Regex("\"[A-ZÁÉÍÓÚÑ][^\"]{2,}\"").findAll(estilo).map { it.value }.toList()

        assertTrue("KindStyle vuelve a llevar el nombre escrito a mano: $literales", literales.isEmpty())
    }

    @Test
    fun `T-010 cada texto del formulario existe y se usa`() {
        // Una clave en strings.xml que nadie usa es texto huerfano; una usada que no existe ni compila. Se
        // comprueba el sentido que el compilador no vigila: que no sobre ninguna.
        val claves = Regex("""name="(business_form_[a-z_]+|business_kind_[a-z_]+)"""")
            .findAll(strings).map { it.groupValues[1] }.toList()
        assertTrue("No se encontraron los textos del formulario en strings.xml.", claves.size >= 20)

        val usadas = Regex("""R\.string\.(business_form_[a-z_]+|business_kind_[a-z_]+)""")
            .findAll(pantalla + estilos).map { it.groupValues[1] }.toSet()
        assertEquals("Textos en strings.xml que nadie usa.", emptyList<String>(), claves.filterNot { it in usadas })
    }
}
