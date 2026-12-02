package mx.petmate.app.ui.panel

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import mx.petmate.app.R
import mx.petmate.app.domain.model.BusinessKind
import mx.petmate.app.domain.model.DashboardSummary
import mx.petmate.app.ui.business.BusinessPhoto
import mx.petmate.app.ui.business.KindBadge
import mx.petmate.app.ui.business.style
import mx.petmate.app.ui.components.PetMatePreviews
import mx.petmate.app.ui.theme.PetMateEdelTheme
import mx.petmate.app.ui.theme.petMateColors

/** Etiquetas para pruebas de interfaz de la portada del panel (spec 012, T-010). */
object BusinessHeaderTags {
    const val PHOTO = "panel_header_photo"
    const val NAME = "panel_header_name"
    const val COUNTER_OVERDUE = "panel_counter_overdue"
    const val COUNTER_SOON = "panel_counter_soon"
    const val COUNTER_UNREAD = "panel_counter_unread"
}

/**
 * Portada del negocio y resumen de alertas del panel (spec 012, T-010, A-01 y A-02).
 *
 * Muestra nombre, tipos de negocio, foto y los tres contadores ([DashboardSummary]):
 * atrasadas, proximas y mensajes sin leer. Los contadores se muestran siempre,
 * incluso cuando su valor es cero (C-06). Los calculos de atraso vienen del servidor.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessHeader(
    name: String,
    kinds: List<BusinessKind>,
    photoUrl: String?,
    summary: DashboardSummary,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val extra = MaterialTheme.petMateColors
    val primaryKind = kinds.firstOrNull() ?: BusinessKind.Store
    val photoModifier = Modifier
        .fillMaxSize()
        .testTag(BusinessHeaderTags.PHOTO)

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp),
        ) {
            if (!photoUrl.isNullOrBlank()) {
                val fallback = painterResource(primaryKind.style().photo)
                AsyncImage(
                    model = photoUrl,
                    contentDescription = stringResource(R.string.dashboard_header_photo_cd, name),
                    placeholder = fallback,
                    error = fallback,
                    contentScale = ContentScale.Crop,
                    modifier = photoModifier,
                )
            } else {
                BusinessPhoto(
                    kind = primaryKind,
                    modifier = photoModifier,
                    radius = 0.dp,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f)),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(18.dp)
                    .statusBarsPadding(),
            ) {
                Text(
                    text = stringResource(R.string.dashboard_header_section),
                    color = Color.White.copy(alpha = 0.85f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                Text(
                    text = name,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 26.sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(BusinessHeaderTags.NAME),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 6.dp),
                ) {
                    kinds.forEach { kind ->
                        KindBadge(kind)
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            color = Color.White,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.CenterVertically),
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
        ) {
            SummaryCounterChip(
                count = summary.overdue,
                label = stringResource(R.string.dashboard_counter_overdue),
                highlightColor = if (summary.overdue > 0) extra.alert else extra.ink2,
                containerColor = if (summary.overdue > 0) extra.alertSoft else extra.surface2,
                modifier = Modifier
                    .weight(1f)
                    .testTag(BusinessHeaderTags.COUNTER_OVERDUE),
            )
            SummaryCounterChip(
                count = summary.soon,
                label = stringResource(R.string.dashboard_counter_soon),
                highlightColor = if (summary.soon > 0) extra.sunInk else extra.ink2,
                containerColor = if (summary.soon > 0) extra.sunSoft else extra.surface2,
                modifier = Modifier
                    .weight(1f)
                    .testTag(BusinessHeaderTags.COUNTER_SOON),
            )
            SummaryCounterChip(
                count = summary.unreadMessages,
                label = stringResource(R.string.dashboard_counter_unread),
                highlightColor = if (summary.unreadMessages > 0) extra.brandText else extra.ink2,
                containerColor = if (summary.unreadMessages > 0) extra.brandSoft else extra.surface2,
                modifier = Modifier
                    .weight(1f)
                    .testTag(BusinessHeaderTags.COUNTER_UNREAD),
            )
        }
    }
}

@Composable
private fun SummaryCounterChip(
    count: Int,
    label: String,
    highlightColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        // Un contador es UNA cosa para quien lo oye: "3, atrasadas". Sin fusionar, TalkBack lee dos nodos sueltos
        // ("3" y luego "Atrasadas") y la prueba no puede leer el numero junto a su etiqueta.
        modifier = modifier.semantics(mergeDescendants = true) {},
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = highlightColor,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@PetMatePreviews
@Composable
private fun BusinessHeaderPreview() {
    PetMateEdelTheme {
        BusinessHeader(
            name = "Veterinaria San Marcos",
            kinds = listOf(BusinessKind.Veterinary, BusinessKind.Store),
            photoUrl = null,
            summary = DashboardSummary(overdue = 2, soon = 4, unreadMessages = 0),
            subtitle = "Lun a Vie 09:00–18:00",
        )
    }
}
