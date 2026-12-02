package mx.petmate.app.ui.seguimiento

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.domain.model.FollowupNote
import mx.petmate.app.domain.usecase.ReviewDateClass
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Bitacora y distintivo de la proxima revision (spec 015, T-010, C-06 y C-12).
 *
 * El criterio de la spec habla de "fecha, autor y nota". El backend guarda fecha y texto pero NO el autor de
 * cada nota, asi que la pantalla no puede mostrarlo y estas pruebas no lo exigen: pedirlo seria probar algo
 * que no existe. Queda anotado como pregunta de contrato, no como defecto de la interfaz.
 */
@RunWith(AndroidJUnit4::class)
class StatusTimelineTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val tresCambios = listOf(
        FollowupNote("2026-11-20T10:00:00Z", "Primera revision"),
        FollowupNote("2026-11-25T10:00:00Z", "Mejora la herida"),
        FollowupNote("2026-11-28T10:00:00Z", "Listo para alta"),
    )

    private fun mostrarBitacora(notas: List<FollowupNote>) {
        compose.setContent { PetMateEdelTheme { StatusTimeline(notes = notas) } }
    }

    private fun mostrarDistintivo(clase: ReviewDateClass, fecha: String?) {
        compose.setContent { PetMateEdelTheme { ReviewDateBadge(reviewClass = clase, date = fecha) } }
    }

    // ---- C-06: tres cambios consecutivos, el mas reciente arriba ----

    @Test
    fun el_cambio_mas_reciente_va_arriba() {
        // Se pasan en orden cronologico a proposito: si la pantalla se limitara a pintar la lista como llega,
        // la nota mas vieja quedaria arriba y esta prueba lo delataria.
        mostrarBitacora(tresCambios)

        // Se compara la posicion en pantalla de cada nota, no su indice en el arbol: lo que importa es lo que
        // la persona ve arriba.
        val reciente = compose.onNodeWithText("Listo para alta").getUnclippedBoundsInRoot().top
        val media = compose.onNodeWithText("Mejora la herida").getUnclippedBoundsInRoot().top
        val vieja = compose.onNodeWithText("Primera revision").getUnclippedBoundsInRoot().top

        assertTrue("La nota mas reciente debe ir arriba de la intermedia.", reciente < media)
        assertTrue("La intermedia debe ir arriba de la mas vieja.", media < vieja)
        compose.onAllNodesWithTag(FollowUpTags.TIMELINE_ITEM).assertCountEquals(3)
    }

    @Test
    fun cada_cambio_muestra_su_fecha_y_su_nota() {
        mostrarBitacora(tresCambios)

        // La marca ISO completa trae hora y zona; a la persona solo le sirve el dia.
        compose.onNodeWithText("2026-11-28").assertIsDisplayed()
        compose.onNodeWithText("Listo para alta").assertIsDisplayed()
    }

    @Test
    fun sin_notas_dice_que_no_hay_en_vez_de_quedar_en_blanco() {
        mostrarBitacora(emptyList())

        compose.onNodeWithText(context.getString(R.string.followup_timeline_empty)).assertIsDisplayed()
        compose.onAllNodesWithTag(FollowUpTags.TIMELINE_ITEM).assertCountEquals(0)
    }

    // ---- C-12: el distintivo segun la clasificacion ----

    @Test
    fun una_revision_atrasada_lo_dice_con_palabras_ademas_del_color() {
        mostrarDistintivo(ReviewDateClass.Overdue, "2026-11-20")

        // Un daltonico no distingue rojo de verde: lo atrasado tiene que decir "atrasada", no solo pintarse.
        compose.onNodeWithTag(FollowUpTags.REVIEW_BADGE).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.followup_review_overdue, "2026-11-20")).assertIsDisplayed()
    }

    @Test
    fun cada_clasificacion_con_fecha_pinta_su_distintivo() {
        // Compose no deja llamar setContent dos veces en una prueba, asi que las tres clases se pintan juntas
        // y se cuentan: si alguna no pintara su distintivo, faltaria uno.
        compose.setContent {
            PetMateEdelTheme {
                Column {
                    ReviewDateBadge(ReviewDateClass.Urgent, "2026-12-01")
                    ReviewDateBadge(ReviewDateClass.Soon, "2026-12-10")
                    ReviewDateBadge(ReviewDateClass.Normal, "2027-02-01")
                }
            }
        }

        compose.onAllNodesWithTag(FollowUpTags.REVIEW_BADGE).assertCountEquals(3)
    }

    @Test
    fun sin_fecha_no_pinta_nada() {
        // Un seguimiento sin proxima revision es valido (nextReviewInDays es nullable en el contrato). Pintar
        // un distintivo vacio o con "null" seria peor que no pintar nada.
        mostrarDistintivo(ReviewDateClass.None, null)

        compose.onAllNodesWithTag(FollowUpTags.REVIEW_BADGE).assertCountEquals(0)
    }
}
