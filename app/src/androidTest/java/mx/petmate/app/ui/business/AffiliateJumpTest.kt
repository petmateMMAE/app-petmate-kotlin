package mx.petmate.app.ui.business

import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import java.lang.reflect.Proxy
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.BusinessKind
import mx.petmate.app.domain.model.OwnBusiness
import mx.petmate.app.domain.model.User
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.domain.repository.BusinessRepository
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * Salto al modo negocio al terminar la afiliacion (spec 011, T-013, C-09).
 * (Lleva Hilt de pruebas solo porque el pedido de permiso de la pantalla busca su componente.)
 *
 * La pantalla real se queda en el paso 1, asi que el mapa OSM nunca se dibuja: el "doble del mapa" es no
 * llegar a el. `finish` se llama desde la prueba con unas coordenadas fijas, como lo haria el boton del paso 3.
 */
@HiltAndroidTest
class AffiliateJumpTest {

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createComposeRule()

    @Before
    fun grantLocation() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val pkg = instrumentation.targetContext.packageName
        val output = instrumentation.uiAutomation
            .executeShellCommand("pm grant $pkg android.permission.ACCESS_FINE_LOCATION")
        ParcelFileDescriptor.AutoCloseInputStream(output).use {
            it.readBytes()
        } // leerlo hasta el final asegura que el permiso ya quedo dado
    }

    private val calls = mutableListOf<String>()
    private val created = OwnBusiness(
        "b1", BusinessKind.Veterinary, "Clinica", "5555555555", null, "Calle 1", null, 19.43, -99.13, null, emptyMap()
    )

    /** Doble por proxy: solo contesta lo que el alta usa; cualquier otra llamada tronaria a proposito. */
    private inline fun <reified T : Any> double(crossinline answer: (String) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            calls += method.name
            answer(method.name)
        } as T

    @Test
    fun alTerminarLaAfiliacionSePideElModoNegocio() {
        val business = double<BusinessRepository> { name ->
            when (name) {
                "createBusiness" -> AppResult.Success(created)
                "readAffiliationDraft" -> AppResult.Success(null)
                "saveAffiliationDraft", "clearAffiliationDraft" -> AppResult.Success(Unit)
                else -> error("llamada inesperada: $name")
            }
        }
        val auth = double<AuthRepository> { name ->
            when (name) {
                "refreshSession" -> AppResult.Success(User("u1", "Mariana", "m@correo.com"))
                "setBusinessMode" -> Unit
                else -> error("llamada inesperada: $name")
            }
        }
        val viewModel = AffiliateViewModel(business, auth)
        compose.setContent { PetMateEdelTheme { AffiliateScreen(viewModel, onBackClick = {}) } }
        compose.onNodeWithText("Paso 1 de 3: tus datos").assertExists()

        viewModel.finish(19.43, -99.13)
        compose.waitUntil(5_000) { "setBusinessMode" in calls }

        assertEquals(
            listOf("createBusiness", "refreshSession", "setBusinessMode"),
            calls.filterNot { it.endsWith("AffiliationDraft") }
        )
    }
}
