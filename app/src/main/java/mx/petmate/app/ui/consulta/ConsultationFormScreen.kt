package mx.petmate.app.ui.consulta

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.petmate.app.R
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle
import mx.petmate.app.ui.pets.PetBottomAction
import mx.petmate.app.ui.pets.PetScaffoldColumn
import mx.petmate.app.ui.pets.PetTopBar
import mx.petmate.app.ui.theme.petMateColors

/** Nueva consulta y receta (spec 014, T-010 a T-012). */
@Composable
fun ConsultationFormScreen(
    petId: String,
    petName: String,
    onBackClick: () -> Unit,
    onSaved: () -> Unit,
    modifier: Modifier = Modifier,
    /** Recibe el id de la consulta recien creada, antes de [onSaved] (spec 015, T-011). */
    onSavedWithId: (String) -> Unit = {},
    viewModel: ConsultationViewModel = hiltViewModel(key = "consultation-$petId")
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val colors = MaterialTheme.petMateColors
    LaunchedEffect(petId) { viewModel.open(petId) }
    var newService by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.savedId) {
        state.savedId?.let {
            viewModel.consumeSaved()
            onSavedWithId(it)
            onSaved()
        }
    }

    PetScaffoldColumn(
        modifier = modifier.fillMaxSize(),
        top = {
            PetTopBar(
                title = stringResource(R.string.consultation_title),
                subtitle = stringResource(R.string.consultation_pet, petName),
                onBackClick = onBackClick
            )
        },
        bottom = {
            PetBottomAction {
                PetMateButton(
                    stringResource(R.string.consultation_save),
                    viewModel::submit,
                    loading = state.isSubmitting,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp)
        ) {
            state.error?.let { Text(it.asString(), color = colors.alert) }
            if (state.restored) {
                Text(stringResource(R.string.consultation_draft_restored), color = colors.ink2)
                PetMateButton(
                    stringResource(R.string.consultation_draft_discard),
                    viewModel::discard,
                    style = PetMateButtonStyle.Outline,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            ClinicalSection(state, viewModel::onReason, viewModel::onDiagnosis, viewModel::onWeight)
            PrescriptionSection(state, viewModel::addMedication, viewModel::onMedication, viewModel::removeMedication)
            ChargeSection(
                state,
                ChargeCallbacks(
                    onAdd = viewModel::addLine,
                    onRemove = viewModel::removeLine,
                    onTax = viewModel::onTax,
                    onPayment = viewModel::onPayment,
                    onNewService = {
                        viewModel.clearServiceError()
                        newService = true
                    }
                )
            )
        }
    }

    if (newService) {
        NewServiceDialog(
            isSaving = state.isCreatingService,
            error = state.serviceError,
            onCreate = { name, price -> viewModel.createService(name, price) { newService = false } },
            onDismiss = { newService = false }
        )
    }
}
