package mx.petmate.app.ui.components.sync

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.launch
import mx.petmate.app.domain.sync.SyncEntityRef
import mx.petmate.app.domain.sync.SyncEntityType
import mx.petmate.app.domain.sync.SyncStatus
import mx.petmate.app.domain.sync.SyncStatusRepository

@HiltViewModel
class SyncStatusViewModel @Inject constructor(private val repository: SyncStatusRepository) : ViewModel() {

    fun observe(ref: SyncEntityRef) = repository.observeStatus(ref)

    fun retry(ref: SyncEntityRef) {
        viewModelScope.launch { repository.retry(ref) }
    }
}

/** Indicador de los cambios pendientes de una mascota (spec 005, T-008, C-11). */
@Composable
fun PetSyncStatus(petId: String, modifier: Modifier = Modifier, viewModel: SyncStatusViewModel = hiltViewModel()) {
    val ref = SyncEntityRef(SyncEntityType.Pet, petId)
    val flow = remember(petId) { viewModel.observe(ref) }
    val status by flow.collectAsStateWithLifecycle(SyncStatus.Synced)
    SyncStatusIndicator(status = status, onRetry = { viewModel.retry(ref) }, modifier = modifier)
}
