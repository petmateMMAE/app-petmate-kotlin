package mx.petmate.app.ui.sharing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import mx.petmate.app.R
import mx.petmate.app.domain.model.NearbyBusiness
import mx.petmate.app.ui.business.style
import mx.petmate.app.ui.components.ErrorNotice
import mx.petmate.app.ui.components.PetMateButton
import mx.petmate.app.ui.components.PetMateButtonStyle
import mx.petmate.app.ui.map.formatDistance
import mx.petmate.app.ui.pets.PetLoading
import mx.petmate.app.ui.theme.petMateColors

/**
 * Con quien compartir: los negocios del directorio y "cualquier veterinaria" ([selectedId] nulo). Solo se elige,
 * no se crean ni se editan (spec 009, T-004).
 */
@Composable
fun BusinessSelector(
    businesses: List<NearbyBusiness>,
    selectedId: String?,
    isLoading: Boolean,
    hasFailed: Boolean,
    onSelect: (String?) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier.fillMaxWidth()) {
        if (isLoading) PetLoading()
        businesses.forEach { business ->
            val open = if (business.isOpen) stringResource(R.string.share_vet_open) else ""
            val subtitle = stringResource(
                R.string.share_business_subtitle,
                stringResource(business.kind.style().nameRes),
                formatDistance(business.distanceMeters)
            )
            ShareOption(business.name, subtitle + open, selectedId == business.id) { onSelect(business.id) }
        }
        if (hasFailed) {
            ErrorNotice(stringResource(R.string.share_vets_error))
            PetMateButton(
                stringResource(R.string.share_vets_retry),
                onRetry,
                style = PetMateButtonStyle.Outline,
                modifier = Modifier.fillMaxWidth()
            )
        } else if (!isLoading && businesses.isEmpty()) {
            Text(stringResource(R.string.share_vets_empty), color = MaterialTheme.petMateColors.ink2)
        }
        ShareOption(
            stringResource(R.string.share_any_title),
            stringResource(R.string.share_any_subtitle),
            selectedId == null
        ) { onSelect(null) }
    }
}

@Composable
internal fun ShareOption(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    val extra = MaterialTheme.petMateColors
    val primary = MaterialTheme.colorScheme.primary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) extra.brandSoft else MaterialTheme.colorScheme.surface)
            .border(2.dp, if (selected) primary else extra.line, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Bold)
            if (subtitle.isNotEmpty()) Text(subtitle, color = extra.ink2, fontSize = 13.sp)
        }
        if (selected) {
            Icon(
                painterResource(R.drawable.ic_pm_check),
                contentDescription = null,
                tint = primary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
