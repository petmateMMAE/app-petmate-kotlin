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
        val fg = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
        // Burbuja como la maqueta: foto adentro, hora y estado abajo a la derecha.
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .widthIn(max = 300.dp)
                .background(
                    if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                    RoundedCornerShape(20.dp, 20.dp, if (mine) 6.dp else 20.dp, if (mine) 20.dp else 6.dp)
                )
                .padding(if (photoUrl != null) 6.dp else 12.dp)
        ) {
            if (photoUrl != null) {
                AsyncImage(
                    model = photoUrl,
                    contentDescription = stringResource(R.string.chat_photo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(220.dp, 170.dp).clip(RoundedCornerShape(16.dp))
                )
            }
            Text(
                text,
                color = fg,
                modifier = Modifier.align(Alignment.Start).padding(
                    horizontal = if (photoUrl != null) 6.dp else 0.dp,
                    vertical = if (photoUrl != null) 6.dp else 0.dp
                )
            )
            val status = if (mine) " " + message.status.mark() else ""
            Text(
                "${localTime(message.sentAt)}$status",
                style = MaterialTheme.typography.labelSmall,
                color = if (message.status == MessageStatus.Failed) colors.alert else fg.copy(alpha = 0.7f),
                modifier = Modifier.padding(horizontal = if (photoUrl != null) 6.dp else 0.dp)
            )
        }
        if (message.status == MessageStatus.Failed) {
            PetMateSmallButton(stringResource(R.string.chat_retry), onRetry)
        }
    }
}

private fun MessageStatus.mark(): String = when (this) {
    MessageStatus.Pending -> "🕓"
    MessageStatus.Sent -> "✓"
    MessageStatus.Delivered -> "✓✓"
    MessageStatus.Failed -> "⚠"
}

/** ISO-8601 UTC a hora local. Sin `java.time` (minSdk 24); si no se entiende, se muestra tal cual. */
private fun localTime(iso: String): String {
    val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    val date = parser.parse(iso, ParsePosition(0)) ?: return iso
    return SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(date)
}
