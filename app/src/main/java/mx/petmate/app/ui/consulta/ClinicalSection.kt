package mx.petmate.app.ui.consulta

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import mx.petmate.app.R
import mx.petmate.app.ui.components.PetMateTextField

/** Motivo, diagnostico y peso; la seccion se pliega (spec 014, T-011 y D-08). */
@Composable
fun ClinicalSection(
    state: ConsultationUiState,
    onReason: (String) -> Unit,
    onDiagnosis: (String) -> Unit,
    onWeight: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by rememberSaveable { mutableStateOf(true) }
    // Un error escondido no se puede corregir.
    val open = expanded || state.fieldErrors.keys.any { it == "reason" || it == "diagnosis" || it == "weightKg" }
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            stringResource(if (open) R.string.consultation_clinical_open else R.string.consultation_clinical_closed),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.fillMaxWidth().clickable { expanded = !open }.padding(vertical = 12.dp)
        )
        if (open) {
            PetMateTextField(
                value = state.reason,
                onValueChange = onReason,
                label = stringResource(R.string.consultation_reason),
                placeholder = stringResource(R.string.consultation_reason_hint),
                required = true,
                error = state.fieldErrors["reason"]
            )
            PetMateTextField(
                value = state.diagnosis,
                onValueChange = onDiagnosis,
                label = stringResource(R.string.consultation_diagnosis),
                placeholder = stringResource(R.string.consultation_diagnosis_hint),
                required = true,
                error = state.fieldErrors["diagnosis"]
            )
            PetMateTextField(
                value = state.weightKg,
                onValueChange = onWeight,
                label = stringResource(R.string.consultation_weight),
                placeholder = stringResource(R.string.consultation_weight_hint),
                keyboardType = KeyboardType.Decimal,
                error = state.fieldErrors["weightKg"]
            )
        }
    }
}
