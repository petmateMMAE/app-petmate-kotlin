package mx.petmate.app.domain.usecase

import mx.petmate.app.domain.model.ChargeCapture
import mx.petmate.app.domain.model.MedicationDraft

/** Por que no se acepta un campo de la consulta. */
enum class ConsultationFieldError {
    Required,
    TooLong,
    WeightRange,
    TooManyMedications,
    NoCharge,
    NoPayment,
    TooManyLines
}

/** [errors] va por clave de campo: `reason`, `diagnosis`, `weightKg`, `medications` o `med_<i>_<campo>`. */
data class ConsultationCheck(val errors: Map<String, ConsultationFieldError>, val weightKg: Double?) {
    val isValid: Boolean get() = errors.isEmpty()
}

/**
 * Reglas de la parte clinica y la receta antes de guardar (spec 014, T-005; limites de pm-131).
 *
 * Con [charge], exige al menos un renglon y la forma de pago (spec 014, C-10 y C-11); sin el, solo se revisa la
 * parte clinica.
 */
class ValidateConsultationUseCase {

    operator fun invoke(
        reason: String,
        diagnosis: String,
        weightKgText: String,
        medications: List<MedicationDraft>,
        charge: ChargeCapture? = null
    ): ConsultationCheck {
        val errors = mutableMapOf<String, ConsultationFieldError>()
        checkText("reason", reason, errors)
        checkText("diagnosis", diagnosis, errors)

        val weight = weightKgText.trim().replace(",", ".")
        val parsed = weight.toDoubleOrNull()?.takeIf { it in WEIGHT_MIN..WEIGHT_MAX }
        if (weight.isNotEmpty() && parsed == null) errors["weightKg"] = ConsultationFieldError.WeightRange

        if (medications.size > MEDICATIONS_MAX) errors["medications"] = ConsultationFieldError.TooManyMedications
        medications.forEachIndexed { index, med ->
            val fields = mapOf(
                "name" to med.name,
                "dose" to med.dose,
                "frequency" to med.frequency,
                "duration" to med.duration
            )
            fields.filterValues { it.isBlank() }.keys.forEach {
                errors["med_${index}_$it"] =
                    ConsultationFieldError.Required
            }
        }
        charge?.let { checkCharge(it, errors) }
        return ConsultationCheck(errors, parsed)
    }

    private fun checkCharge(charge: ChargeCapture, errors: MutableMap<String, ConsultationFieldError>) {
        if (charge.lines.isEmpty()) errors["charge"] = ConsultationFieldError.NoCharge
        if (charge.lines.size > LINES_MAX) errors["charge"] = ConsultationFieldError.TooManyLines
        if (charge.paymentMethod == null) errors["payment"] = ConsultationFieldError.NoPayment
    }

    private fun checkText(key: String, value: String, errors: MutableMap<String, ConsultationFieldError>) {
        val text = value.trim()
        if (text.isEmpty()) {
            errors[key] = ConsultationFieldError.Required
        } else if (text.length > TEXT_MAX) {
            errors[key] = ConsultationFieldError.TooLong
        }
    }

    companion object {
        const val TEXT_MAX = 500
        const val MEDICATIONS_MAX = 10
        const val LINES_MAX = 30
        const val WEIGHT_MIN = 0.1
        const val WEIGHT_MAX = 200.0
    }
}
