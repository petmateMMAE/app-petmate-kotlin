package mx.petmate.app.ui.business

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.petmate.app.R
import mx.petmate.app.core.ui.UiText
import mx.petmate.app.domain.model.DewormingType
import mx.petmate.app.domain.model.MedicationDraft
import mx.petmate.app.domain.usecase.PetDates
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle
import mx.petmate.app.ui.components.PetMateIconButton
import mx.petmate.app.ui.components.PetMateTextField
import mx.petmate.app.ui.pets.PetBottomAction
import mx.petmate.app.ui.pets.PetScaffoldColumn
import mx.petmate.app.ui.pets.PetSectionTitle
import mx.petmate.app.ui.pets.PetTopBar
import mx.petmate.app.ui.theme.petMateColors

// =====================================================================================================
// 2. Pantalla de Aplicar Vacuna por Veterinaria
// =====================================================================================================

@Composable
fun VaccineByBusinessScreen(
    petId: String,
    petName: String,
    onBackClick: () -> Unit,
    onSaved: () -> Unit,
    viewModel: VeterinaryActionViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val extra = MaterialTheme.petMateColors

    var name by rememberSaveable { mutableStateOf("") }
    var appliedOn by rememberSaveable { mutableStateOf(PetDates.today()) }
    var batch by rememberSaveable { mutableStateOf("") }
    var nextDoseOn by rememberSaveable { mutableStateOf("") }

    PetScaffoldColumn(
        modifier = modifier.fillMaxSize(),
        top = {
            PetTopBar(
                title = "Aplicar vacuna",
                subtitle = "Mascota: $petName",
                onBackClick = onBackClick,
            )
        },
        bottom = {
            PetBottomAction {
                PetMateButton(
                    text = if (state.isSubmitting) "Guardando..." else "Guardar vacuna",
                    onClick = {
                        viewModel.createVaccine(
                            petId = petId,
                            name = name,
                            appliedOn = appliedOn,
                            batch = batch,
                            nextDoseOn = nextDoseOn.ifBlank { null },
                            onSuccess = onSaved,
                        )
                    },
                    enabled = !state.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
        ) {
            state.error?.let { err ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(extra.alertSoft)
                        .padding(14.dp),
                ) {
                    Text(err.asString(), color = extra.alert, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
                Spacer(Modifier.height(12.dp))
            }

            PetMateTextField(
                value = name,
                onValueChange = { name = it; viewModel.clearError() },
                label = "Nombre de la vacuna",
                placeholder = "Ej. Rabia, Séxtuple, Desparasitante...",
                required = true,
                error = state.fieldErrors["name"],
            )

            PetMateTextField(
                value = appliedOn,
                onValueChange = { appliedOn = it; viewModel.clearError() },
                label = "Fecha de aplicación (AAAA-MM-DD)",
                placeholder = "AAAA-MM-DD",
                required = true,
                hint = "No puede ser una fecha futura",
                error = state.fieldErrors["appliedOn"],
            )

            PetMateTextField(
                value = batch,
                onValueChange = { batch = it; viewModel.clearError() },
                label = "Lote (opcional)",
                placeholder = "Ej. L-2026-X4",
            )

            PetMateTextField(
                value = nextDoseOn,
                onValueChange = { nextDoseOn = it; viewModel.clearError() },
                label = "Próxima dosis (AAAA-MM-DD, opcional)",
                placeholder = "AAAA-MM-DD",
                hint = "Debe ser posterior a la fecha de aplicación",
                error = state.fieldErrors["nextDoseOn"],
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}

// =====================================================================================================
// 3. Pantalla de Aplicar Desparasitación por Veterinaria
// =====================================================================================================

@Composable
fun DewormByBusinessScreen(
    petId: String,
    petName: String,
    onBackClick: () -> Unit,
    onSaved: () -> Unit,
    viewModel: VeterinaryActionViewModel = hiltViewModel(),
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val extra = MaterialTheme.petMateColors

    var product by rememberSaveable { mutableStateOf("") }
    var appliedOn by rememberSaveable { mutableStateOf(PetDates.today()) }
    var type by rememberSaveable { mutableStateOf(DewormingType.Internal) }
    var nextOn by rememberSaveable { mutableStateOf("") }

    PetScaffoldColumn(
        modifier = modifier.fillMaxSize(),
        top = {
            PetTopBar(
                title = "Aplicar desparasitación",
                subtitle = "Mascota: $petName",
                onBackClick = onBackClick,
            )
        },
        bottom = {
            PetBottomAction {
                PetMateButton(
                    text = if (state.isSubmitting) "Guardando..." else "Guardar desparasitación",
                    onClick = {
                        viewModel.createDeworming(
                            petId = petId,
                            product = product,
                            appliedOn = appliedOn,
                            type = type,
                            nextOn = nextOn.ifBlank { null },
                            onSuccess = onSaved,
                        )
                    },
                    enabled = !state.isSubmitting,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
        ) {
            state.error?.let { err ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(extra.alertSoft)
                        .padding(14.dp),
                ) {
                    Text(err.asString(), color = extra.alert, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
                Spacer(Modifier.height(12.dp))
            }

            PetMateTextField(
                value = product,
                onValueChange = { product = it; viewModel.clearError() },
                label = "Producto desparasitante",
                placeholder = "Ej. Nexgard, Bravecto, Drontal...",
                required = true,
                error = state.fieldErrors["product"],
            )

            Text("Tipo de desparasitación", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val isInternal = type == DewormingType.Internal
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isInternal) MaterialTheme.colorScheme.primary else extra.surface2)
                        .clickable { type = DewormingType.Internal }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Interna",
                        color = if (isInternal) Color.White else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                }
                val isExternal = type == DewormingType.External
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isExternal) MaterialTheme.colorScheme.primary else extra.surface2)
                        .clickable { type = DewormingType.External }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Externa",
                        color = if (isExternal) Color.White else MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))

            PetMateTextField(
                value = appliedOn,
                onValueChange = { appliedOn = it; viewModel.clearError() },
                label = "Fecha de aplicación (AAAA-MM-DD)",
                placeholder = "AAAA-MM-DD",
                required = true,
                hint = "No puede ser una fecha futura",
                error = state.fieldErrors["appliedOn"],
            )

            PetMateTextField(
                value = nextOn,
                onValueChange = { nextOn = it; viewModel.clearError() },
                label = "Próxima desparasitación (AAAA-MM-DD, opcional)",
                placeholder = "AAAA-MM-DD",
                hint = "Debe ser una fecha futura",
                error = state.fieldErrors["nextOn"],
            )

            Spacer(Modifier.height(24.dp))
        }
    }
}
