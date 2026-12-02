package mx.petmate.app.ui.consulta

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mx.petmate.app.R
import mx.petmate.app.domain.model.MedicationDraft
import mx.petmate.app.domain.usecase.ValidateConsultationUseCase
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle
import mx.petmate.app.ui.components.PetMateTextField
import mx.petmate.app.ui.theme.petMateColors

/** Receta con varios medicamentos; vacia tambien es valida (spec 014, T-012). */
@Composable
fun PrescriptionSection(
    state: ConsultationUiState,
    onAdd: () -> Unit,
    onChange: (Int, MedicationDraft) -> Unit,
    onRemove: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.petMateColors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier.fillMaxWidth()) {
        Text(stringResource(R.string.consultation_prescription), style = MaterialTheme.typography.titleMedium)
        if (state.medications.isEmpty()) {
            Text(stringResource(R.string.consultation_prescription_empty), color = colors.ink2)
        }
        state.medications.forEachIndexed { index, med ->
            fun error(field: String) = state.fieldErrors["med_${index}_$field"]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, colors.line, RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
                    .padding(14.dp)
            ) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.consultation_medication, index + 1), fontWeight = FontWeight.Bold)
                    Text(
                        stringResource(R.string.consultation_remove),
                        color = colors.alert,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { onRemove(index) }.padding(8.dp)
                    )
                }
                PetMateTextField(
                    value = med.name,
                    onValueChange = { onChange(index, med.copy(name = it)) },
                    label = stringResource(R.string.consultation_med_name),
                    required = true,
                    error = error("name")
                )
                PetMateTextField(
                    value = med.dose,
                    onValueChange = { onChange(index, med.copy(dose = it)) },
                    label = stringResource(R.string.consultation_med_dose),
                    required = true,
                    error = error("dose")
                )
                PetMateTextField(
                    value = med.frequency,
                    onValueChange = { onChange(index, med.copy(frequency = it)) },
                    label = stringResource(R.string.consultation_med_frequency),
                    required = true,
                    error = error("frequency")
                )
                PetMateTextField(
                    value = med.duration,
                    onValueChange = { onChange(index, med.copy(duration = it)) },
                    label = stringResource(R.string.consultation_med_duration),
                    required = true,
                    error = error("duration")
                )
                PetMateTextField(
                    value = med.instructions.orEmpty(),
                    onValueChange = { onChange(index, med.copy(instructions = it.ifEmpty { null })) },
                    label = stringResource(R.string.consultation_med_instructions)
                )
            }
        }
        if (state.medications.size < ValidateConsultationUseCase.MEDICATIONS_MAX) {
            PetMateButton(
                stringResource(R.string.consultation_add_medication),
                onAdd,
                style = PetMateButtonStyle.Outline,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
