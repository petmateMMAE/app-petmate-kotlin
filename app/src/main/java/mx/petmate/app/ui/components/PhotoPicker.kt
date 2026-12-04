package mx.petmate.app.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.launch
import mx.petmate.app.R
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.images.readPhotoAsJpeg
import mx.petmate.app.domain.permissions.PermissionType
import mx.petmate.app.ui.components.permissions.rememberPermissionRequest
import mx.petmate.app.ui.theme.petMateColors

@HiltViewModel
class PhotoPickerViewModel @Inject constructor(val dispatchers: DispatcherProvider) : ViewModel()

/**
 * Elegir una foto de la galeria (sin permiso) o tomarla con la camara (spec 007, T-005; spec 016, T-011).
 * Entrega un JPEG que cabe en [maxBytes]. Sin permiso de camara queda la galeria.
 */
@Composable
fun PhotoPicker(
    maxBytes: Int,
    onPhoto: (ByteArray) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    viewModel: PhotoPickerViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.petMateColors
    var problem by rememberSaveable { mutableStateOf<Int?>(null) }
    val capture = remember { File(File(context.cacheDir, "photos"), "capture.jpg") }

    fun use(uri: Uri, cleanUp: () -> Unit = {}) {
        scope.launch {
            val jpeg = readPhotoAsJpeg(context, uri, maxBytes, viewModel.dispatchers.io)
            cleanUp()
            problem = if (jpeg == null) R.string.photo_error else null
            jpeg?.let(onPhoto)
        }
    }

    fun captureUri(): Uri = FileProvider.getUriForFile(context, "${context.packageName}.photos", capture)

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { use(it) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) use(captureUri()) { capture.delete() } else capture.delete()
    }
    val askCamera = rememberPermissionRequest(
        type = PermissionType.Camera,
        onGranted = {
            problem = null
            capture.parentFile?.mkdirs()
            runCatching { camera.launch(captureUri()) }.onFailure { problem = R.string.photo_no_camera }
        },
        onDenied = { problem = R.string.photo_camera_denied }
    )

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PetMateSmallButton(
                stringResource(R.string.photo_gallery),
                {
                    if (enabled) {
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                }
            )
            PetMateSmallButton(stringResource(R.string.photo_camera), { if (enabled) askCamera() })
        }
        problem?.let { Text(stringResource(it), color = colors.alert) }
    }
}
