package mx.petmate.app.ui.consulta

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.domain.model.ChargeLine
import mx.petmate.app.domain.model.ChargeType
import mx.petmate.app.domain.model.Money
import mx.petmate.app.domain.model.PaymentMethod
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Seccion de cobro: totales, quitar renglones y forma de pago (spec 014, T-013). */
class ChargeSectionTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var removed = -1
    private var added: Triple<String, ChargeType, String>? = null
    private var paid: PaymentMethod? = null

    private fun show() {
        val state = ConsultationUiState(
            lines = listOf(ChargeLine("Consulta", ChargeType.Service, Money(10000), 2)),
            taxPercent = "16"
        )
        compose.setContent {
            PetMateEdelTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ChargeSection(
                        state,
                        ChargeCallbacks(
                            onAdd = { concept, type, price, _ ->
                                added = Triple(concept, type, price)
                                true
                            },
                            onRemove = { removed = it },
                            onPayment = { paid = it }
                        )
                    )
                }
            }
        }
    }

    @Test
    fun muestraElTotalConImpuesto() {
        show()

        compose.onNodeWithText(context.getString(R.string.charge_amount, "232.00")).performScrollTo()
    }

    @Test
    fun quitarUnRenglonYElegirPago() {
        show()

        compose.onAllNodesWithText(context.getString(R.string.consultation_remove))[0].performClick()
        compose.onNodeWithText(context.getString(R.string.charge_cash)).performScrollTo().performClick()

        assertEquals(0, removed)
        assertEquals(PaymentMethod.Cash, paid)
    }

    @Test
    fun agregaUnaMedicinaYRegistraTransferencia() {
        show()

        compose.onNodeWithText(context.getString(R.string.charge_type_medicine)).performScrollTo().performClick()
        val campos = compose.onAllNodes(hasSetTextAction())
        campos[0].performScrollTo().performTextInput("Antibiotico")
        campos[1].performScrollTo().performTextInput("80")
        compose.onNodeWithText(context.getString(R.string.charge_add_line)).performScrollTo().performClick()
        compose.onNodeWithText(context.getString(R.string.charge_transfer)).performScrollTo().performClick()

        assertEquals(Triple("Antibiotico", ChargeType.Medicine, "80"), added)
        assertEquals(PaymentMethod.Transfer, paid)
    }
}
