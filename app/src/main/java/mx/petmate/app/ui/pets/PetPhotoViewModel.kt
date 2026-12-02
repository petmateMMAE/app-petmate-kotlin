package mx.petmate.app.ui.pets

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.petmate.app.R
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.moderation.ContentGate
import mx.petmate.app.domain.repository.PhotoRepository
import mx.petmate.app.ui.components.PhotoPicker

data class PetPhotoUiState(
    val urls: Map<String, String> = emptyMap(),
    val isUploading: Boolean = false,
    val failed: Boolean = false
)

/** Fotos subidas de las mascotas: se sube directo y la URL firmada se pide cada vez que se muestra. */
@HiltViewModel
class PetPhotoViewModel @Inject constructor(private val repository: PhotoRepository) : ViewModel() {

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
        _state.update { it.copy(isUploading = true, failed = false) }
        viewModelScope.launch {
            val result = ContentGate.image(jpeg) { repository.uploadPetPhoto(petId, it) }
            _state.update {
                when (result) {
                    is AppResult.Success -> it.copy(isUploading = false, urls = it.urls + (petId to result.data))
                    is AppResult.Failure -> it.copy(isUploading = false, failed = true)
                }
            }
        }
    }
}

/** URL temporal de la foto subida de [petId], o null si no tiene o no hay red. */
@Composable
fun uploadedPetPhotoUrl(petId: String, viewModel: PetPhotoViewModel = hiltViewModel()): String? {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(petId) { viewModel.load(petId) }
    return state.urls[petId]
}

/** Botones para subir la foto de una mascota ya guardada. */
@Composable
fun PetPhotoUpload(petId: String, viewModel: PetPhotoViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column {
        PhotoPicker(PhotoRepository.PET_MAX_BYTES, { viewModel.upload(petId, it) }, enabled = !state.isUploading)
        if (state.isUploading) Text(stringResource(R.string.photo_uploading))
        if (state.failed) Text(stringResource(R.string.photo_upload_failed))
    }
}
