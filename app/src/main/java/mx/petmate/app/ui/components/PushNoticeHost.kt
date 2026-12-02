package mx.petmate.app.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.delay
import mx.petmate.app.R
import mx.petmate.app.domain.push.ForegroundNotice
import mx.petmate.app.domain.push.ForegroundNotices
import mx.petmate.app.ui.components.permissions.InAppNotice
import mx.petmate.app.ui.theme.petMateColors

@HiltViewModel
class PushNoticeViewModel @Inject constructor(source: ForegroundNotices) : ViewModel() {
    val notices = source.notices
}

private const val VISIBLE_MILLIS = 6_000L

/** Aviso interno para los mensajes que llegan con la app abierta (spec 006, T-003). */
@Composable
fun PushNoticeHost(
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PushNoticeViewModel = hiltViewModel()
) {
    var current by remember { mutableStateOf<ForegroundNotice?>(null) }
    LaunchedEffect(viewModel) { viewModel.notices.collect { current = it } }
    LaunchedEffect(current) {
        if (current != null) {
            delay(VISIBLE_MILLIS)
            current = null
        }
    }
    val notice = current ?: return
    val colors = MaterialTheme.petMateColors
    InAppNotice(
        title = notice.title,
        body = notice.body,
        icon = R.drawable.ic_pm_bell,
        container = colors.brandSoft,
        content = colors.brandText,
        actionText = stringResource(if (notice.link == null) R.string.notice_close else R.string.notice_open),
        onAction = {
            notice.link?.let(onOpen)
            current = null
        },
        modifier = modifier.statusBarsPadding().padding(12.dp)
    )
}
