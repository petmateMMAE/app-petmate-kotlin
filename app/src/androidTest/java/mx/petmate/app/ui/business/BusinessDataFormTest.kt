package mx.petmate.app.ui.business

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.domain.model.BusinessKind
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Paso 1 de afiliacion: datos y tipo del negocio (spec 011, T-010, C-02 y C-03).
 *
 * UNA DIFERENCIA ENTRE EL CRITERIO Y LA PANTALLA, comprobada al escribir esto:
 *
 *  El criterio dice "uno o varios tipos". La pantalla ofrece UNO ("Elige uno") y el modelo guarda un solo
 *  `kind`. Coincide con el backend, que da un tipo por negocio, asi que el desactualizado es el criterio.
 *  Estas pruebas verifican la seleccion de un tipo, que es lo que existe.
 *
 * Los textos se buscan con `context.getString(...)` y no como literales: salen de `strings.xml` (01/12/2026), y
 * una prueba con el texto copiado pasaria o fallaria por un cambio de redaccion en lugar de por un defecto.
 *
 * `BusinessDataForm` no tiene estado propio (recibe el formulario y devuelve cambios), asi que se prueba sin
 * ViewModel: la propia prueba guarda el estado y aplica los cambios.
 */
@RunWith(AndroidJUnit4::class)
class BusinessDataFormTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private var form by mutableStateOf(BusinessForm())

    private fun mostrar(editing: Boolean = false, conErrores: Map<String, Int> = emptyMap()) {
        form = BusinessForm(errors = conErrores)
        compose.setContent {
            PetMateEdelTheme {
                BusinessDataForm(
                    form = form,
                    onForm = { cambio -> form = cambio(form) },
                    onToggleDay = { dia -> form = form.copy(days = form.days.toggle(dia)) },
                    editing = editing,
                    onKind = { tipo -> form = form.copy(kind = tipo) }
                )
            }
        }
    }

    private fun Set<String>.toggle(x: String) = if (x in this) this - x else this + x

    @Test
    fun captura_nombre_telefono_y_descripcion() {
        mostrar()

        // Los campos de texto salen en orden: nombre, telefono, WhatsApp, direccion, descripcion.
        val campos = compose.onAllNodes(hasSetTextAction())
        campos[0].performTextInput("Veterinaria Luna")
        campos[1].performTextInput("5512345678")

        assertEquals("Veterinaria Luna", form.name)
        assertEquals("5512345678", form.phone)
    }

    @Test
    fun el_nombre_se_recorta_a_80_caracteres() {
        mostrar()

        compose.onAllNodes(hasSetTextAction())[0].performTextInput("x".repeat(120))

        // El limite lo pone la pantalla, no el backend: pegar un parrafo entero no debe llegar a la peticion.
        assertEquals(80, form.name.length)
    }

    @Test
    fun se_puede_elegir_un_tipo_de_negocio() {
        mostrar()
        assertNull("Al empezar no hay tipo elegido.", form.kind)

        compose.onNodeWithText(context.getString(R.string.business_kind_store)).performScrollTo().performClick()

        assertEquals(BusinessKind.Store, form.kind)
    }

    @Test
    fun cambiar_de_tipo_reemplaza_al_anterior_porque_es_uno_solo() {
        mostrar()

        compose.onNodeWithText(context.getString(R.string.business_kind_store)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.business_kind_grooming)).performScrollTo().performClick()

        // Si fueran varios, quedaria Store ademas de Grooming. Es un tipo por negocio, como el backend.
        assertEquals(BusinessKind.Grooming, form.kind)
    }

    @Test
    fun la_cedula_solo_se_pide_a_las_veterinarias() {
        mostrar()

        // Subcadena: al ser obligatorio la etiqueta lleva un asterisco y la coincidencia exacta no la encuentra, lo que
        // haria pasar esta comprobacion previa por la razon equivocada (no la encontraria ni despues).
        compose.onNodeWithText(
            context.getString(R.string.business_form_license_label),
            substring = true
        ).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.business_kind_veterinary)).performScrollTo().performClick()

        // Solo las veterinarias registran consultas y vacunas, y para eso se les pide la cedula.
        compose.onNodeWithText(
            context.getString(R.string.business_form_license_label),
            substring = true
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun al_editar_no_se_vuelve_a_pedir_el_tipo() {
        mostrar(editing = true)

        // El tipo no cambia despues de afiliarse: pedirlo otra vez invitaria a cambiarlo y el backend no lo permite.
        compose.onNodeWithText(context.getString(R.string.business_form_kind_title)).assertDoesNotExist()
    }
}
