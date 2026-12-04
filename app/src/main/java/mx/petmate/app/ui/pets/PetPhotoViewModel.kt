package mx.petmate.app.ui.pets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil.compose.AsyncImage
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.upload.UploadProgress
import mx.petmate.app.domain.moderation.ContentGate
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejected
import mx.petmate.app.domain.repository.PhotoRepository
import mx.petmate.app.ui.components.PhotoPicker

data class PetPhotoUiState(
    val urls: Map<String, String> = emptyMap(),
    val isUploading: Boolean = false,
    val failed: Boolean = false,
    /** Sin red: quedo guardada y se sube sola. */
    val queued: Boolean = false,
    /** El moderador no la acepto. */
    val rejected: Boolean = false,
    /** Foto elegida en el alta, antes de que la mascota exista. */
    val forNewPet: ByteArray? = null
)

/** Fotos subidas de las mascotas: se sube directo y la URL firmada se pide cada vez que se muestra. */
@HiltViewModel
class PetPhotoViewModel @Inject constructor(
    private val repository: PhotoRepository,
    private val moderation: ModerationGateway
) : ViewModel() {

    private val _state = MutableStateFlow(PetPhotoUiState())
    val state: StateFlow<PetPhotoUiState> = _state.asStateFlow()

    fun load(petId: String) {
        viewModelScope.launch {
            val url = (repository.petPhotoUrl(petId) as? AppResult.Success)?.data ?: return@launch
            _state.update { it.copy(urls = it.urls + (petId to url)) }
        }
    }

    fun upload(petId: String, jpeg: ByteArray) {
        if (_state.value.isUploading) return
        viewModelScope.launch { send(petId, jpeg) }
    }

    fun chooseForNewPet(jpeg: ByteArray) = _state.update { it.copy(forNewPet = jpeg) }

    /** La mascota ya existe: sube la foto elegida en el alta y despues sigue con [then]. */
    fun attachToNewPet(petId: String, then: () -> Unit) {
        val jpeg = _state.value.forNewPet ?: return then()
        viewModelScope.launch {
            send(petId, jpeg)
            _state.update { it.copy(forNewPet = null) }
            then()
        }
    }

    private suspend fun send(petId: String, jpeg: ByteArray) {
        UploadProgress.set(0f)
        _state.update { it.copy(isUploading = true, failed = false, queued = false, rejected = false) }
        val result = ContentGate.image(moderation, jpeg) { bytes, ok -> repository.uploadPetPhoto(petId, bytes, ok) }
        if (result is AppResult.Success) {
            _state.update { it.copy(isUploading = false, urls = it.urls + (petId to result.data)) }
            return
        }
        val error = (result as AppResult.Failure).error
        val cause = (error as? AppError.Unknown)?.cause
        if (cause is ModerationRejected.NotAllowed) {
            _state.update { it.copy(isUploading = false, rejected = true) }
            return
        }
        // Sin red, sin poder revisarla o mascota que aun no llega al servidor: a la cola, que la revisa al enviar.
        val canWait = error == AppError.Network ||
            error == AppError.Timeout ||
            cause == ModerationRejected.CouldNotValidate ||
            petId.startsWith(LOCAL_ID_PREFIX)
        val queued = canWait && repository.queuePetPhoto(petId, jpeg) is AppResult.Success
        _state.update { it.copy(isUploading = false, queued = queued, failed = !queued) }
    }

    private companion object {
        const val LOCAL_ID_PREFIX = "local-"
    }
}

/** Barra con el porcentaje de la subida de la foto. */
@Composable
fun UploadProgressBar() {
    val progress by UploadProgress.value.collectAsStateWithLifecycle()
    Column {
        Text("Subiendo foto… ${(progress * PERCENT).toInt()}%  No cierres esta pantalla.")
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
    }
}

private const val PERCENT = 100

/** URL temporal de la foto subida de [petId], o null si no tiene o no hay red. */
@Composable
fun uploadedPetPhotoUrl(petId: String, viewModel: PetPhotoViewModel = hiltViewModel()): String? {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Al volver (p. ej. de editar) se pide otra vez: la URL guardada puede ser de la foto anterior.
    LifecycleResumeEffect(petId) {
        viewModel.load(petId)
        onPauseOrDispose { }
    }
    return state.urls[petId]
}

/** Botones para subir la foto de una mascota ya guardada. */
@Composable
fun PetPhotoUpload(petId: String, viewModel: PetPhotoViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column {
        PhotoPicker(PhotoRepository.PET_MAX_BYTES, { viewModel.upload(petId, it) }, enabled = !state.isUploading)
        if (state.isUploading) UploadProgressBar()
        if (state.failed) Text(stringResource(R.string.photo_upload_failed))
        if (state.queued) Text(stringResource(R.string.photo_queued))
        if (state.rejected) Text(stringResource(R.string.moderation_content_not_allowed))
    }
}

/** En el alta la foto se elige antes de guardar y se sube cuando la mascota ya tiene id. */
@Composable
fun NewPetPhoto(viewModel: PetPhotoViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column {
        state.forNewPet?.let {
            AsyncImage(model = it, contentDescription = null, modifier = Modifier.size(96.dp))
            Text(stringResource(R.string.photo_ready))
            BreedSuggestions(it)
        }
        PhotoPicker(PhotoRepository.PET_MAX_BYTES, viewModel::chooseForNewPet, enabled = !state.isUploading)
        if (state.isUploading) UploadProgressBar()
    }
}
