package mx.petmate.app.ui.sharing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import mx.petmate.app.R
import mx.petmate.app.domain.model.PetQr
import mx.petmate.app.domain.model.ShareDuration
import mx.petmate.app.domain.model.SharedData
import mx.petmate.app.ui.business.SelectChip
import mx.petmate.app.ui.business.ShareUiState
import mx.petmate.app.ui.business.ShareViewModel
import mx.petmate.app.ui.business.StepTitle
import mx.petmate.app.ui.business.TipBox
import mx.petmate.app.ui.business.label
import mx.petmate.app.ui.components.ErrorNotice
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle
import mx.petmate.app.ui.map.rememberLocationRequest
import mx.petmate.app.ui.pets.PetBottomAction
import mx.petmate.app.ui.pets.PetQrCode
import mx.petmate.app.ui.pets.PetScaffoldColumn
import mx.petmate.app.ui.pets.PetTopBar
import mx.petmate.app.ui.theme.petMateColors

/** Una mascota entre las que se puede elegir. */
data class ShareablePet(val id: String, val name: String)

/** Lo que la pantalla de compartir le pide a quien la usa. */
data class ShareCallbacks(
    val onBack: () -> Unit = {},
    val onSelectPet: (String) -> Unit = {},
    val onSelectBusiness: (String?) -> Unit = {},
    val onRetryBusinesses: () -> Unit = {},
    val onToggle: (SharedData) -> Unit = {},
    val onDuration: (ShareDuration) -> Unit = {},
    val onShare: () -> Unit = {},
    val onShowCurrentQr: () -> Unit = {},
    val onDone: () -> Unit = {}
)

private val SHARE_ITEMS = listOf(
    SharedData.Vaccines to (R.string.share_item_vaccines to R.drawable.ic_pm_syringe),
    SharedData.Dewormings to (R.string.share_item_dewormings to R.drawable.ic_pm_pill),
    SharedData.Weights to (R.string.share_item_weights to R.drawable.ic_pm_weight),
    SharedData.Consultations to (R.string.share_item_consultations to R.drawable.ic_pm_file)
)

/** Compartir historial (spec 009, T-008). */
@Composable
fun ShareScreen(
    viewModel: ShareViewModel,
    pets: List<ShareablePet>,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    onShared: (petId: String, expiresAt: String) -> Unit = { _, _ -> },
    qrViewModel: ShareQrViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val qr by qrViewModel.qr.collectAsStateWithLifecycle()
    val petId = state.selectedPetId ?: viewModel.petId
    val requestLocation = rememberLocationRequest(viewModel::loadVets)
    LaunchedEffect(Unit) { requestLocation(false) }
    LaunchedEffect(petId, state.sharedWith) { if (state.sharedWith != null) qrViewModel.load(petId) }

    ShareContent(
        state = state,
        petId = petId,
        pets = pets,
        qr = qr,
        callbacks = ShareCallbacks(
            onBack = onBackClick,
            onSelectPet = viewModel::selectPet,
            onSelectBusiness = viewModel::selectBusiness,
            onRetryBusinesses = { requestLocation(false) },
            onToggle = viewModel::toggle,
            onDuration = viewModel::duration,
            onShare = viewModel::share,
            // El QR vigente es el de la pantalla de la que se vino.
            onShowCurrentQr = onBackClick,
            onDone = {
                state.expiresAt?.let { onShared(petId, it) }
                viewModel.dismissShared()
                onBackClick()
            }
        ),
        modifier = modifier
    )
}

/** La pantalla sin ViewModel: solo estado y callbacks. */
@Composable
fun ShareContent(
    state: ShareUiState,
    petId: String,
    pets: List<ShareablePet>,
    qr: PetQr?,
    callbacks: ShareCallbacks,
    modifier: Modifier = Modifier
) {
    val petName = pets.firstOrNull { it.id == petId }?.name.orEmpty()
    val done = state.sharedWith != null

    PetScaffoldColumn(
        modifier = modifier.fillMaxSize(),
        top = {
            PetTopBar(
                title = stringResource(R.string.share_title),
                subtitle = petName.ifBlank { null },
                onBackClick = if (done) callbacks.onDone else callbacks.onBack
            )
        },
        bottom = {
            PetBottomAction {
                if (done) {
                    PetMateButton(
                        stringResource(R.string.share_done_close),
                        callbacks.onDone,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    ShareActions(state, callbacks)
                }
            }
        }
    ) {
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            if (done) {
                ShareResult(state, petName, qr)
            } else {
                ShareForm(state, petId, petName, pets, callbacks)
            }
        }
    }
}

@Composable
private fun ShareActions(state: ShareUiState, callbacks: ShareCallbacks) {
    Column {
        state.error?.let { ErrorNotice(it, modifier = Modifier.padding(bottom = 10.dp)) }
        if (state.offline) {
            PetMateButton(
                stringResource(R.string.share_show_current_qr),
                callbacks.onShowCurrentQr,
                style = PetMateButtonStyle.Outline,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            )
        }
        PetMateButton(
            stringResource(R.string.share_action),
            callbacks.onShare,
            icon = R.drawable.ic_pm_shield,
            loading = state.saving,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareForm(
    state: ShareUiState,
    petId: String,
    petName: String,
    pets: List<ShareablePet>,
    callbacks: ShareCallbacks
) {
    val extra = MaterialTheme.petMateColors
    // El paso de la mascota solo aparece cuando hay entre que elegir.
    val offset = if (pets.size > 1) 1 else 0
    TipBox(stringResource(R.string.share_tip))
    if (offset == 1) {
        StepTitle(1, stringResource(R.string.share_step_pet))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            pets.forEach { ShareOption(it.name, "", it.id == petId) { callbacks.onSelectPet(it.id) } }
        }
    }
    StepTitle(1 + offset, stringResource(R.string.share_step_who))
    BusinessSelector(
        businesses = state.vets,
        selectedId = state.businessId,
        isLoading = state.loadingVets,
        hasFailed = state.vetsFailed,
        onSelect = callbacks.onSelectBusiness,
        onRetry = callbacks.onRetryBusinesses
    )
    StepTitle(2 + offset, stringResource(R.string.share_step_what))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SelectChip(
            stringResource(R.string.share_item_allergies),
            selected = true,
            onClick = {},
            icon = R.drawable.ic_pm_lock,
            enabled = false
        )
        SHARE_ITEMS.forEach { (item, meta) ->
            SelectChip(
                stringResource(meta.first),
                selected = item in state.data,
                onClick = { callbacks.onToggle(item) },
                icon = if (item in state.data) R.drawable.ic_pm_check else meta.second
            )
        }
    }
    val name = petName.ifBlank { stringResource(R.string.share_success_pet_fallback) }
    Text(
        stringResource(R.string.share_allergies_note, name),
        color = extra.ink2,
        fontSize = 13.sp,
        modifier = Modifier.padding(top = 8.dp)
    )
    StepTitle(3 + offset, stringResource(R.string.share_step_duration))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 24.dp)) {
        ShareDuration.entries.forEach {
            SelectChip(
                stringResource(it.label()),
                selected = state.duration == it,
                onClick = { callbacks.onDuration(it) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** El QR de la mascota con lo que le queda a la autorizacion; al vencer deja de mostrarse (R-07). */
@Composable
private fun ShareResult(state: ShareUiState, petName: String, qr: PetQr?) {
    var expired by remember(state.expiresAt) { mutableStateOf(false) }
    val extra = MaterialTheme.petMateColors
    val name = petName.ifBlank { stringResource(R.string.share_success_pet_fallback) }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
    ) {
        Text(stringResource(R.string.share_done_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            stringResource(
                R.string.share_success_body,
                state.sharedWith.orEmpty(),
                stringResource(state.duration.label()),
                name
            ),
            textAlign = TextAlign.Center,
            color = extra.ink2
        )
        ShareCountdown(state.expiresAt, onExpired = { expired = true })
        if (!expired) {
            if (qr == null) {
                Text(stringResource(R.string.share_qr_unavailable), color = extra.ink2, textAlign = TextAlign.Center)
            } else {
                Box(Modifier.background(extra.qrBackground, RoundedCornerShape(28.dp)).padding(20.dp)) {
                    PetQrCode(content = qr.token, size = 220.dp)
                }
                Text(qr.shortCode, style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}
