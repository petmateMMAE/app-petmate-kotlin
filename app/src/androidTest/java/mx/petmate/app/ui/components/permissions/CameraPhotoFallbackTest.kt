package mx.petmate.app.ui.components.permissions

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Degradación de cámara y de fotos (spec 003, T-007, R-06 y R-07).
 *
 * Son los dos permisos que más se niegan, y el criterio pide que cada uno explique **qué se pierde y cómo
 * recuperarlo**, no solo que avise. Sin cámara se dicta el código a mano; sin foto se ven las iniciales.
 */
@RunWith(AndroidJUnit4::class)
class CameraPhotoFallbackTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun showCamera(): () -> Int {
        var retries = 0
        compose.setContent {
            PetMateEdelTheme {
                CameraFallback(onRetry = { retries += 1 })
            }
        }
        return { retries }
    }

    private fun showPhoto(name: String): () -> Int {
        var picks = 0
        compose.setContent {
            PetMateEdelTheme {
                PhotoFallback(name = name, onPickAgain = { picks += 1 })
            }
        }
        return { picks }
    }

    // ---- R-06: sin cámara ----

    @Test
    fun sin_camara_se_ofrece_escribir_el_codigo_a_mano() {
        showCamera()

        compose.onNodeWithText(context.getString(R.string.permission_fallback_camera_title)).assertIsDisplayed()
        // El cuerpo es el que dice la salida: el código de 8 caracteres debajo del QR.
        compose.onNodeWithText(context.getString(R.string.permission_fallback_camera_body)).assertIsDisplayed()
    }

    @Test
    fun sin_camara_se_puede_reintentar_y_avisa() {
        val retries = showCamera()

        compose.onNodeWithTag(PermissionFallbackTags.ACTION).performClick()

        assertEquals(1, retries())
    }

    // ---- R-07: sin foto ----

    @Test
    fun sin_foto_se_muestran_las_iniciales_de_la_mascota() {
        showPhoto("Don Gato")

        compose.onNodeWithTag(PHOTO_FALLBACK_INITIALS_TAG).assertIsDisplayed()
        compose.onNodeWithText("DG").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.permission_fallback_photo_body)).assertIsDisplayed()
    }

    @Test
    fun sin_foto_se_puede_volver_a_elegir_y_avisa() {
        val picks = showPhoto("Luna")

        compose.onNodeWithText("L").assertIsDisplayed()
        compose.onNodeWithTag(PermissionFallbackTags.ACTION).performClick()

        assertEquals(1, picks())
    }
}
