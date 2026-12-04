package mx.petmate.app.ui.consulta

import mx.petmate.app.core.ui.UiText
import mx.petmate.app.domain.model.BusinessService
import mx.petmate.app.domain.model.ChargeLine
import mx.petmate.app.domain.model.ChargeSummary
import mx.petmate.app.domain.model.MedicationDraft
import mx.petmate.app.domain.model.PaymentMethod
import mx.petmate.app.domain.model.TaxRate
import mx.petmate.app.domain.usecase.CalculateChargeUseCase

/** Estado del formulario de consulta (spec 014, T-010). */
data class ConsultationUiState(
    val reason: String = "",
    val diagnosis: String = "",
    val weightKg: String = "",
    val medications: List<MedicationDraft> = emptyList(),
    val lines: List<ChargeLine> = emptyList(),
    /** IVA en porcentaje, tal como se escribe; vacio es sin impuesto. */
    val taxPercent: String = "",
    val payment: PaymentMethod? = null,
    /** Catalogo del negocio, para agregar renglones de un toque. */
    val services: List<BusinessService> = emptyList(),
    val isCreatingService: Boolean = false,
    val serviceError: UiText? = null,
    /** Se recupero un borrador guardado: se avisa y se puede descartar. */
    val restored: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: UiText? = null,
    val fieldErrors: Map<String, UiText> = emptyMap(),
    /** Id de la consulta guardada; la pantalla lo consume y llama a [ConsultationViewModel.consumeSaved]. */
    val savedId: String? = null
) {
    /** null cuando lo escrito no es una tasa entre 0 y 100. */
    val taxRate: TaxRate?
        get() = if (taxPercent.isBlank()) {
            TaxRate.Exempt
        } else {
            TaxRate.ofPercent(taxPercent.replace(",", ".").toDoubleOrNull())
        }

    val summary: ChargeSummary get() = CalculateChargeUseCase()(lines, taxRate ?: TaxRate.Exempt)

    val isEmpty: Boolean
        get() = listOf(reason, diagnosis, weightKg, taxPercent).all { it.isBlank() } &&
            medications.isEmpty() &&
            lines.isEmpty() &&
            payment == null
}
