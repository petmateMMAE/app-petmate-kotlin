package mx.petmate.app.ui.sharing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import mx.petmate.app.core.result.getOrNull
import mx.petmate.app.domain.model.PetQr
import mx.petmate.app.domain.repository.PetRepository

/** El QR de la mascota elegida, para mostrarlo tras compartir. */
@HiltViewModel
class ShareQrViewModel @Inject constructor(private val repository: PetRepository) : ViewModel() {

    private val _qr = MutableStateFlow<PetQr?>(null)
    val qr: StateFlow<PetQr?> = _qr.asStateFlow()

    fun load(petId: String) {
        _qr.value = null
        viewModelScope.launch { _qr.value = repository.getQr(petId).getOrNull() }
    }
}
