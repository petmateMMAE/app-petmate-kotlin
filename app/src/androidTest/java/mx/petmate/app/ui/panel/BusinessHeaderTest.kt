package mx.petmate.app.ui.panel

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.domain.model.BusinessKind
import mx.petmate.app.domain.model.DashboardSummary
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Portada del negocio y contadores del panel (spec 012, T-010, C-02 y C-06).
 */
@RunWith(AndroidJUnit4::class)
class BusinessHeaderTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun C02_muestra_nombre_tipos_y_foto_del_negocio() {
        compose.setContent {
            PetMateEdelTheme {
                BusinessHeader(
                    name = "Clínica Patitas",
                    kinds = listOf(BusinessKind.Veterinary, BusinessKind.Grooming),
                    photoUrl = null,
                    summary = DashboardSummary(),
                )
            }
        }

        compose.onNodeWithTag(BusinessHeaderTags.NAME).assertTextContains("Clínica Patitas")
        compose.onNodeWithTag(BusinessHeaderTags.PHOTO).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.business_kind_veterinary)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.business_kind_grooming)).assertIsDisplayed()
    }

    @Test
    fun C06_muestra_contadores_de_atrasadas_proximas_y_sin_leer() {
        compose.setContent {
            PetMateEdelTheme {
                BusinessHeader(
                    name = "Vet Luna",
                    kinds = listOf(BusinessKind.Veterinary),
                    photoUrl = null,
                    summary = DashboardSummary(overdue = 3, soon = 5, unreadMessages = 7),
                )
            }
        }

        compose.onNodeWithTag(BusinessHeaderTags.COUNTER_OVERDUE).assertTextContains("3")
        compose.onNodeWithTag(BusinessHeaderTags.COUNTER_OVERDUE)
            .assertTextContains(context.getString(R.string.dashboard_counter_overdue))
        compose.onNodeWithTag(BusinessHeaderTags.COUNTER_SOON).assertTextContains("5")
        compose.onNodeWithTag(BusinessHeaderTags.COUNTER_SOON)
            .assertTextContains(context.getString(R.string.dashboard_counter_soon))
        compose.onNodeWithTag(BusinessHeaderTags.COUNTER_UNREAD).assertTextContains("7")
        compose.onNodeWithTag(BusinessHeaderTags.COUNTER_UNREAD)
            .assertTextContains(context.getString(R.string.dashboard_counter_unread))
    }

    @Test
    fun C06_con_cero_mensajes_y_cero_alertas_muestra_cero_sin_ocultar() {
        compose.setContent {
            PetMateEdelTheme {
                BusinessHeader(
                    name = "Tienda Huellitas",
                    kinds = listOf(BusinessKind.Store),
                    photoUrl = null,
                    summary = DashboardSummary(overdue = 0, soon = 0, unreadMessages = 0),
                )
            }
        }

        compose.onNodeWithTag(BusinessHeaderTags.COUNTER_OVERDUE).assertIsDisplayed().assertTextContains("0")
        compose.onNodeWithTag(BusinessHeaderTags.COUNTER_SOON).assertIsDisplayed().assertTextContains("0")
        compose.onNodeWithTag(BusinessHeaderTags.COUNTER_UNREAD).assertIsDisplayed().assertTextContains("0")
    }
}
