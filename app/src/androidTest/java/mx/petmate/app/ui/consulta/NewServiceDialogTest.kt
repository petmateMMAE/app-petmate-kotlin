package mx.petmate.app.ui.consulta

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Dialogo de servicio nuevo (spec 014, T-014). */
class NewServiceDialogTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun muestraElErrorYPermiteCrear() {
        var calls = 0
        compose.setContent {
            PetMateEdelTheme {
                NewServiceDialog(false, UiText.Resource(R.string.service_new_failed), { _, _ -> calls++ }, {})
            }
        }

        compose.onNodeWithText(context.getString(R.string.service_new_failed)).assertExists()
        compose.onNodeWithText(context.getString(R.string.service_new_create)).performClick()

        assertEquals(1, calls)
    }
}
