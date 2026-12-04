package mx.petmate.app.ui.chat

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import mx.petmate.app.R
import mx.petmate.app.domain.model.Message
import mx.petmate.app.domain.model.MessageContent
import mx.petmate.app.domain.model.MessageStatus
import mx.petmate.app.ui.components.PetMateSmallButton
import mx.petmate.app.ui.theme.petMateColors

/** Un mensaje: los propios a la derecha, con su autor, hora y estado (spec 016, T-009). */
@Composable
fun MessageBubble(message: Message, modifier: Modifier = Modifier, photoUrl: String? = null, onRetry: () -> Unit = {}) {
    val mine = message.isFrom(Message.AUTHOR_ME)
    val colors = MaterialTheme.petMateColors
    Column(
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        modifier = modifier.fillMaxWidth()
    ) {
        val text = when (val content = message.content) {
            is MessageContent.Text -> content.text
            is MessageContent.Image -> content.caption ?: stringResource(R.string.chat_photo)
        }
        if (photoUrl != null) {
            AsyncImage(
                model = photoUrl,
                contentDescription = stringResource(R.string.chat_photo),
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(200.dp, 160.dp).clip(RoundedCornerShape(14.dp))
            )
        }
        Text(
            text,
            color = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    RoundedCornerShape(18.dp, 18.dp, if (mine) 6.dp else 18.dp, if (mine) 18.dp else 6.dp)
                )
                .padding(12.dp)
        )
        val status = if (mine) " · " + stringResource(message.status.label()) else ""
        Text(
            "${localTime(message.sentAt)}$status",
            style = MaterialTheme.typography.labelSmall,
            color = if (message.status == MessageStatus.Failed) colors.alert else colors.ink2
        )
        if (message.status == MessageStatus.Failed) {
            PetMateSmallButton(stringResource(R.string.chat_retry), onRetry)
        }
    }
}

@StringRes
private fun MessageStatus.label(): Int = when (this) {
    MessageStatus.Pending -> R.string.chat_status_pending
    MessageStatus.Sent -> R.string.chat_status_sent
    MessageStatus.Delivered -> R.string.chat_status_delivered
    MessageStatus.Failed -> R.string.chat_status_failed
}

/** ISO-8601 UTC a hora local. Sin `java.time` (minSdk 24); si no se entiende, se muestra tal cual. */
private fun localTime(iso: String): String {
    val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    val date = parser.parse(iso, ParsePosition(0)) ?: return iso
    return SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(date)
}
