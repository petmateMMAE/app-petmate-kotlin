package mx.petmate.app.ui.panel

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import mx.petmate.app.ui.business.DashboardTags
import mx.petmate.app.ui.business.StaleNotice
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** El aviso del panel sin conexion (spec 012, T-013, C-11). */
@RunWith(AndroidJUnit4::class)
class StaleNoticeTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun con_el_refresco_fallido_se_ve_el_aviso() {
        compose.setContent { PetMateEdelTheme { StaleNotice(stale = true) } }

        compose.onNodeWithTag(DashboardTags.STALE).assertExists()
    }

    @Test
    fun con_datos_al_dia_no_hay_aviso() {
        compose.setContent { PetMateEdelTheme { StaleNotice(stale = false) } }

        compose.onNodeWithTag(DashboardTags.STALE).assertDoesNotExist()
    }
}
