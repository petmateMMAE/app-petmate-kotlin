package mx.petmate.app.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import mx.petmate.app.R
import mx.petmate.app.ui.theme.petMateColors

/** Indica que esta activo el modo negocio y permite volver a las mascotas (spec 011, T-013). */
@Composable
fun ModeSwitcher(onSwitchToOwner: () -> Unit, modifier: Modifier = Modifier, unread: Int = 0) {
    val colors = MaterialTheme.petMateColors
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth().background(colors.brandSoft).statusBarsPadding().padding(start = 18.dp)
    ) {
        val mode = stringResource(R.string.mode_business)
        val label = if (unread > 0) "$mode · " + stringResource(R.string.mode_unread, unread) else mode
        Text(label, color = colors.brandText, fontWeight = FontWeight.Bold)
        Text(
            stringResource(R.string.mode_to_owner),
            color = colors.brandText,
            fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.clickable(onClick = onSwitchToOwner).padding(horizontal = 18.dp, vertical = 14.dp)
        )
    }
}
