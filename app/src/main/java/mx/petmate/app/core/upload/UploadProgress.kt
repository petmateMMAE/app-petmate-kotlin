package mx.petmate.app.core.upload

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Avance (0 a 1) de la foto que se esta subiendo; lo escribe la capa de red y lo lee la pantalla. */
object UploadProgress {
    private val _value = MutableStateFlow(0f)
    val value: StateFlow<Float> = _value.asStateFlow()

    fun set(progress: Float) {
        _value.value = progress.coerceIn(0f, 1f)
    }
}
