package mx.petmate.app.ui.business

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejected
import mx.petmate.app.domain.repository.PhotoRepository
import mx.petmate.app.ui.components.PhotoPicker

data class BusinessPhotoUiState(
    val url: String? = null,
    val isUploading: Boolean = false,
    val failed: Boolean = false,
    /** El moderador no la acepto (spec 011, A-11). */
    val rejected: Boolean = false
)

/** Foto del local: pasa por la moderacion y se sube; la URL publica se usa de inmediato en la vista previa. */
@HiltViewModel
class BusinessPhotoViewModel @Inject constructor(
    private val repository: PhotoRepository,
    private val moderation: ModerationGateway
) : ViewModel() {

    private val _state = MutableStateFlow(BusinessPhotoUiState(url = repository.savedBusinessPhoto()))
    val state: StateFlow<BusinessPhotoUiState> = _state.asStateFlow()

    fun upload(jpeg: ByteArray) {
        if (_state.value.isUploading) return
        _state.update { it.copy(isUploading = true, failed = false, rejected = false) }
        viewModelScope.launch {
            val result = ContentGate.image(moderation, jpeg) { bytes, ok -> repository.uploadBusinessPhoto(bytes, ok) }
            when {
                result is AppResult.Success -> _state.update { it.copy(isUploading = false, url = result.data) }
                ((result as AppResult.Failure).error as? mx.petmate.app.core.result.AppError.Unknown)?.cause
                    is ModerationRejected.NotAllowed -> _state.update { it.copy(isUploading = false, rejected = true) }
                else -> _state.update { it.copy(isUploading = false, failed = true) }
            }
        }
    }
}

/** Selector de la foto del local, con los avisos de subida, rechazo y falla. */
@Composable
fun BusinessPhotoUpload(viewModel: BusinessPhotoViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column {
        PhotoPicker(PhotoRepository.BUSINESS_MAX_BYTES, viewModel::upload, enabled = !state.isUploading)
        if (state.isUploading) Text(stringResource(R.string.photo_uploading))
        if (state.failed) Text(stringResource(R.string.photo_upload_failed))
        if (state.rejected) Text(stringResource(R.string.moderation_content_not_allowed))
    }
}
