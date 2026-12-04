package mx.petmate.app.ui.consulta

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.BusinessService
import mx.petmate.app.domain.model.ChargeCapture
import mx.petmate.app.domain.model.ChargeLine
import mx.petmate.app.domain.model.ChargeType
import mx.petmate.app.domain.model.Consultation
import mx.petmate.app.domain.model.ConsultationDraft
import mx.petmate.app.domain.model.MedicationDraft
import mx.petmate.app.domain.model.Money
import mx.petmate.app.domain.model.PaymentMethod
import mx.petmate.app.domain.model.TaxRate
import mx.petmate.app.domain.repository.BusinessRepository
import mx.petmate.app.domain.repository.ConsultationDraftRepository
import mx.petmate.app.domain.repository.VeterinaryRepository
import mx.petmate.app.domain.usecase.ValidateConsultationUseCase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Formulario de consulta con borrador (spec 014, T-010): recuperar, validar, guardar y empezar de cero. */
@OptIn(ExperimentalCoroutinesApi::class)
class ConsultationViewModelTest {

    private val vet = mockk<VeterinaryRepository>()
    private val drafts = mockk<ConsultationDraftRepository>()
    private val businesses = mockk<BusinessRepository>()
    private lateinit var viewModel: ConsultationViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { drafts.get(any()) } returns AppResult.Success(null)
        coEvery { drafts.save(any()) } returns AppResult.Success(Unit)
        coEvery { drafts.delete(any()) } returns AppResult.Success(Unit)
        coEvery { businesses.getServices() } returns AppResult.Success(emptyList())
        viewModel = ConsultationViewModel(vet, drafts, businesses)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun fill() {
        viewModel.onReason("Vomito")
        viewModel.onDiagnosis("Gastritis")
        viewModel.addLine("Consulta", ChargeType.Service, "350", 1)
        viewModel.onPayment(PaymentMethod.Cash)
    }

    @Test
    fun `al abrir recupera el borrador guardado y avisa que se restauro`() {
        val draft = ConsultationDraft("p1", "Cojera", "Esguince", 8.5, listOf(MedicationDraft("A", "1", "8h", "3d")))
        coEvery { drafts.get("p1") } returns AppResult.Success(draft)

        viewModel.open("p1")

        val state = viewModel.state.value
        assertEquals("Cojera", state.reason)
        assertEquals("8.5", state.weightKg)
        assertEquals(1, state.medications.size)
        assertTrue(state.restored)
    }

    @Test
    fun `escribir guarda el borrador y dejar todo vacio lo borra`() {
        viewModel.open("p1")

        viewModel.onReason("Tos")
        coVerify { drafts.save(match { it.petId == "p1" && it.reason == "Tos" }) }

        viewModel.onReason("")
        coVerify { drafts.delete("p1") }
    }

    @Test
    fun `con datos invalidos no guarda y marca los campos`() {
        viewModel.open("p1")
        viewModel.onWeight("201")

        viewModel.submit()

        val state = viewModel.state.value
        assertNotNull(state.error)
        assertTrue(state.fieldErrors.keys.containsAll(listOf("reason", "diagnosis", "weightKg")))
        coVerify(exactly = 0) { vet.createConsultation(any()) }
    }

    @Test
    fun `guardar con exito borra el borrador y la siguiente consulta abre vacia`() {
        coEvery { vet.createConsultation(any()) } returns
            AppResult.Success(mockk<Consultation> { coEvery { id } returns "c1" })
        viewModel.open("p1")
        fill()

        viewModel.submit()

        assertEquals("c1", viewModel.state.value.savedId)
        coVerify { drafts.delete("p1") }
        viewModel.consumeSaved()
        assertTrue(viewModel.state.value.isEmpty)
        assertNull(viewModel.state.value.savedId)
    }

    @Test
    fun `si el servidor rechaza se conserva lo escrito y no se borra el borrador`() {
        coEvery { vet.createConsultation(any()) } returns AppResult.Failure(AppError.Server(409))
        viewModel.open("p1")
        fill()

        viewModel.submit()

        val state = viewModel.state.value
        assertEquals("Vomito", state.reason)
        assertNotNull(state.error)
        assertFalse(state.isSubmitting)
        coVerify(exactly = 0) { drafts.delete("p1") }
    }

    @Test
    fun `quitar el segundo de tres medicamentos deja los correctos y el tope es diez`() {
        viewModel.open("p1")
        repeat(3) { viewModel.addMedication() }
        listOf("A", "B", "C").forEachIndexed { i, n -> viewModel.onMedication(i, MedicationDraft(n, "1", "8h", "3d")) }

        viewModel.removeMedication(1)
        assertEquals(listOf("A", "C"), viewModel.state.value.medications.map { it.name })

        repeat(15) { viewModel.addMedication() }
        assertEquals(10, viewModel.state.value.medications.size)
    }

    @Test
    fun `el total cambia al agregar y quitar renglones`() {
        viewModel.open("p1")
        viewModel.onTax("16")

        viewModel.addLine("Consulta", ChargeType.Service, "100", 2)
        viewModel.addLine("Vacuna", ChargeType.Vaccine, "50.50", 1)
        assertEquals(Money(29058), viewModel.state.value.summary.total)

        viewModel.removeLine(0)
        assertEquals(Money(5858), viewModel.state.value.summary.total)
        coVerify { drafts.save(match { it.charge?.lines?.size == 1 }) }
    }

    @Test
    fun `sin renglones ni forma de pago no se guarda`() {
        viewModel.open("p1")
        viewModel.onReason("Tos")
        viewModel.onDiagnosis("Alergia")

        viewModel.submit()

        assertTrue("charge" in viewModel.state.value.fieldErrors)
        assertTrue("payment" in viewModel.state.value.fieldErrors)
        coVerify(exactly = 0) { vet.createConsultation(any()) }
    }

    @Test
    fun `un servicio nuevo entra al cobro y si falla la consulta no se pierde`() {
        viewModel.open("p1")
        viewModel.onReason("Tos")
        coEvery { businesses.createService("Nebulizacion", null, 120.0) } returns
            AppResult.Failure(AppError.Network)
        viewModel.createService("Nebulizacion", "120") {}
        assertEquals("Tos", viewModel.state.value.reason)
        assertTrue(viewModel.state.value.lines.isEmpty())

        coEvery { businesses.createService("Nebulizacion", null, 120.0) } returns
            AppResult.Success(BusinessService("s1", "Nebulizacion", null, 120.0))
        viewModel.createService("Nebulizacion", "120") {}
        assertEquals(Money(12000), viewModel.state.value.summary.total)
        assertEquals(1, viewModel.state.value.services.size)
    }

    private fun line(i: Int) = ChargeLine("Servicio $i", ChargeType.Service, Money.ofPesos(10))

    @Test
    fun `un borrador con cobro devuelve renglones, impuesto y forma de pago`() {
        val charge = ChargeCapture(listOf(line(1)), TaxRate.ofPercent(16.0)!!, PaymentMethod.Cash)
        coEvery { drafts.get("p1") } returns AppResult.Success(ConsultationDraft("p1", "Tos", "Gripe", charge = charge))

        viewModel.open("p1")

        val state = viewModel.state.value
        assertEquals(1, state.lines.size)
        assertEquals("16", state.taxPercent)
        assertEquals(PaymentMethod.Cash, state.payment)
    }

    @Test
    fun `lo que ya se escribio manda sobre el borrador que llega despues`() {
        viewModel.open("p1")
        viewModel.onReason("Nuevo")

        assertEquals("Nuevo", viewModel.state.value.reason)
        assertFalse(viewModel.state.value.restored)
    }

    @Test
    fun `un renglon sin concepto o pasado el tope no se agrega`() {
        viewModel.open("p1")

        assertFalse(viewModel.addLine("", ChargeType.Service, "10", 1))
        repeat(ValidateConsultationUseCase.LINES_MAX) { viewModel.addLine("S$it", ChargeType.Service, "10", 1) }
        assertFalse(viewModel.addLine("Otro", ChargeType.Service, "10", 1))
        assertEquals(ValidateConsultationUseCase.LINES_MAX, viewModel.state.value.lines.size)
    }

    @Test
    fun `un servicio sin nombre o sin precio avisa y se puede quitar el aviso`() {
        viewModel.open("p1")

        viewModel.createService("", "") {}
        assertNotNull(viewModel.state.value.serviceError)
        viewModel.clearServiceError()

        assertNull(viewModel.state.value.serviceError)
    }

    @Test
    fun `un impuesto que no es numero no deja guardar`() {
        viewModel.open("p1")
        fill()
        viewModel.onTax("abc")

        viewModel.submit()

        assertNotNull(viewModel.state.value.error)
        coVerify(exactly = 0) { vet.createConsultation(any()) }
    }

    @Test
    fun `un borrador con mas renglones que el tope marca el error de renglones`() {
        val lines = (1..ValidateConsultationUseCase.LINES_MAX + 1).map(::line)
        val charge = ChargeCapture(lines, TaxRate.Exempt, PaymentMethod.Cash)
        coEvery { drafts.get("p1") } returns AppResult.Success(ConsultationDraft("p1", "Tos", "Gripe", charge = charge))
        viewModel.open("p1")

        viewModel.submit()

        assertTrue("charge" in viewModel.state.value.fieldErrors)
        coVerify(exactly = 0) { vet.createConsultation(any()) }
    }
}
