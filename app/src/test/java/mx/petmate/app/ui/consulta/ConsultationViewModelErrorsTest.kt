package mx.petmate.app.ui.consulta

import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.result.ValidationReason
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.domain.model.ChargeType
import mx.petmate.app.domain.model.MedicationDraft
import mx.petmate.app.domain.model.PaymentMethod
import mx.petmate.app.domain.repository.BusinessRepository
import mx.petmate.app.domain.repository.ConsultationDraftRepository
import mx.petmate.app.domain.repository.VeterinaryRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Textos de error y edicion de medicamentos del formulario de consulta (spec 014, T-010). */
@OptIn(ExperimentalCoroutinesApi::class)
class ConsultationViewModelErrorsTest {

    private val vet = mockk<VeterinaryRepository>()
    private val drafts = mockk<ConsultationDraftRepository>()
    private val businesses = mockk<BusinessRepository>()
    private lateinit var vm: ConsultationViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { drafts.get(any()) } returns AppResult.Success(null)
        coEvery { drafts.save(any()) } returns AppResult.Success(Unit)
        coEvery { drafts.delete(any()) } returns AppResult.Success(Unit)
        coEvery { businesses.getServices() } returns AppResult.Success(emptyList())
        vm = ConsultationViewModel(vet, drafts, businesses)
        vm.open("p1")
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun resource(key: String) = (vm.state.value.fieldErrors[key] as UiText.Resource).id

    @Test
    fun `un texto demasiado largo y un peso fuera de rango dicen su error`() {
        vm.onReason("a".repeat(600))
        vm.onDiagnosis("ok")
        vm.onWeight("9999")

        vm.submit()

        assertEquals(R.string.veterinary_error_too_long, resource("reason"))
        assertEquals(R.string.veterinary_error_weight_range, resource("weightKg"))
        assertEquals(R.string.veterinary_error_check_fields, (vm.state.value.error as UiText.Resource).id)
    }

    @Test
    fun `un medicamento incompleto marca cada campo que falta`() {
        vm.onReason("Cojera")
        vm.onDiagnosis("Esguince")
        vm.addMedication()

        vm.submit()

        val keys = vm.state.value.fieldErrors.keys
        assertTrue(keys.toString(), keys.any { it.endsWith("_name") })
        assertTrue(keys.any { it.endsWith("_dose") })
        assertTrue(keys.any { it.endsWith("_frequency") })
        assertTrue(keys.any { it.endsWith("_duration") })
    }

    @Test
    fun `sin motivo ni diagnostico pide los dos`() {
        vm.submit()

        assertEquals(R.string.veterinary_error_reason_required, resource("reason"))
        assertEquals(R.string.veterinary_error_diagnosis_required, resource("diagnosis"))
    }

    @Test
    fun `agregar, cambiar y quitar un medicamento edita la lista`() {
        vm.addMedication()
        vm.onMedication(0, MedicationDraft("A", "1", "8h", "3d"))
        assertEquals("A", vm.state.value.medications.single().name)

        vm.removeMedication(0)
        assertTrue(vm.state.value.medications.isEmpty())
    }

    @Test
    fun `no se pasa del maximo de medicamentos`() {
        repeat(20) { vm.addMedication() }

        assertTrue(vm.state.value.medications.size <= 10)
    }

    @Test
    fun `descartar deja el formulario vacio`() {
        vm.onReason("Cojera")

        vm.discard()

        assertEquals("", vm.state.value.reason)
    }

    @Test
    fun `cada fallo del servidor tiene su mensaje`() {
        val cases = listOf(
            AppError.Server(403) to R.string.veterinary_error_grant_expired,
            AppError.Server(400) to R.string.veterinary_error_bad_request,
            AppError.Server(404) to R.string.veterinary_error_pet_not_found,
            AppError.Server(409) to R.string.veterinary_error_conflict,
            AppError.Server(500) to R.string.veterinary_error_server,
            AppError.Network to R.string.veterinary_error_network,
            AppError.Timeout to R.string.consultation_maybe_saved,
            AppError.Unauthorized to R.string.veterinary_error_session,
            AppError.Validation("x", ValidationReason.REQUIRED) to R.string.veterinary_error_field,
            AppError.Unknown() to R.string.veterinary_error_unknown
        )
        vm.addLine("Consulta", ChargeType.Service, "100", 1)
        vm.onPayment(PaymentMethod.Cash)
        cases.forEach { (error, message) ->
            coEvery { vet.createConsultation(any()) } returns AppResult.Failure(error)
            vm.onReason("Cojera")
            vm.onDiagnosis("Esguince")

            vm.submit()

            assertEquals(error.toString(), message, (vm.state.value.error as UiText.Resource).id)
        }
    }

    @Test
    fun `un borrador con demasiados medicamentos dice el maximo`() {
        val many = List(11) { MedicationDraft("A$it", "1", "8h", "3d") }
        val other = ConsultationViewModel(vet, drafts, businesses)
        coEvery { drafts.get("p2") } returns AppResult.Success(
            mx.petmate.app.domain.model.ConsultationDraft("p2", "Cojera", "Esguince", null, many)
        )
        other.open("p2")

        other.submit()

        assertEquals(
            R.string.veterinary_error_medications_max,
            (other.state.value.fieldErrors["medications"] as UiText.Resource).id
        )
    }
}
