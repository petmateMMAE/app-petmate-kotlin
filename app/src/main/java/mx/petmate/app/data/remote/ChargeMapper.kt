package mx.petmate.app.data.remote

import mx.petmate.app.data.remote.dto.ChargeLineDto
import mx.petmate.app.data.remote.dto.ChargeRequestDto
import mx.petmate.app.data.remote.dto.ChargeResponseDto
import mx.petmate.app.domain.model.ChargeCapture
import mx.petmate.app.domain.model.ChargeLine
import mx.petmate.app.domain.model.ChargeType
import mx.petmate.app.domain.model.Money
import mx.petmate.app.domain.model.PaymentMethod
import mx.petmate.app.domain.model.RecordedCharge
import mx.petmate.app.domain.model.TaxRate

/** Sin renglones o sin forma de pago no hay cobro que mandar. */
fun ChargeCapture.toDto(): ChargeRequestDto? {
    val method = paymentMethod ?: return null
    if (lines.isEmpty()) return null
    return ChargeRequestDto(
        lines = lines.map { ChargeLineDto(it.concept, it.type.name, it.unitPrice.cents, it.quantity) },
        taxBasisPoints = taxRate.basisPoints,
        paymentMethod = method.apiValue
    )
}

fun ChargeResponseDto.toDomain() = RecordedCharge(
    lines = lines.mapNotNull { it.toDomain() },
    taxRate = TaxRate.ofBasisPoints(taxBasisPoints) ?: TaxRate.Exempt,
    paymentMethod = PaymentMethod.fromApi(paymentMethod),
    subtotal = Money(subtotalCents),
    tax = Money(taxCents),
    total = Money(totalCents)
)

/** Un renglon que no se entiende se omite; los totales del servidor se muestran igual. */
private fun ChargeLineDto.toDomain(): ChargeLine? {
    val type = ChargeType.entries.firstOrNull { it.name == kind } ?: return null
    if (concept.isBlank() || quantity < 1 || unitPriceCents < 0) return null
    return ChargeLine(concept, type, Money(unitPriceCents), quantity)
}
