package mx.petmate.app.domain.usecase

import mx.petmate.app.domain.model.ChargeCapture
import mx.petmate.app.domain.model.ChargeLine
import mx.petmate.app.domain.model.ChargeType
import mx.petmate.app.domain.model.MedicationDraft
import mx.petmate.app.domain.model.Money
import mx.petmate.app.domain.model.PaymentMethod
import mx.petmate.app.domain.model.TaxRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reglas de la consulta antes de guardar (spec 014, T-005). */
class ValidateConsultationUseCaseTest {

    private val validate = ValidateConsultationUseCase()
    private fun med(name: String = "Amoxicilina") = MedicationDraft(name, "1 tab", "cada 8 h", "5 dias")

    @Test
    fun `una consulta completa y sin peso es valida`() {
        val check = validate("Vomito", "Gastritis", "", listOf(med()))
        assertTrue(check.isValid)
        assertNull(check.weightKg)
    }

    @Test
    fun `motivo y diagnostico son obligatorios y tienen tope`() {
        val check = validate(" ", "x".repeat(501), "", emptyList())
        assertEquals(ConsultationFieldError.Required, check.errors["reason"])
        assertEquals(ConsultationFieldError.TooLong, check.errors["diagnosis"])
    }

    @Test
    fun `el peso 0, 201 y abc son error y 12,5 con coma se acepta`() {
        listOf("0", "201", "abc").forEach {
            assertEquals(it, ConsultationFieldError.WeightRange, validate("a", "b", it, emptyList()).errors["weightKg"])
        }
        assertEquals(12.5, validate("a", "b", "12,5", emptyList()).weightKg!!, 0.0)
    }

    @Test
    fun `mas de diez medicamentos es error y cada campo vacio se marca`() {
        val many = validate("a", "b", "", List(11) { med() })
        assertEquals(ConsultationFieldError.TooManyMedications, many.errors["medications"])
        val empty = validate("a", "b", "", listOf(med(), med(name = "")))
        assertEquals(ConsultationFieldError.Required, empty.errors["med_1_name"])
        assertNull(empty.errors["med_0_name"])
    }

    @Test
    fun `con cobro exige renglones y forma de pago`() {
        val empty = validate("a", "b", "", emptyList(), ChargeCapture())
        assertEquals(ConsultationFieldError.NoCharge, empty.errors["charge"])
        assertEquals(ConsultationFieldError.NoPayment, empty.errors["payment"])

        val line = ChargeLine("Consulta", ChargeType.Service, Money(100))
        val ok = validate("a", "b", "", emptyList(), ChargeCapture(listOf(line), TaxRate.Exempt, PaymentMethod.Cash))
        assertTrue(ok.isValid)
    }
}
