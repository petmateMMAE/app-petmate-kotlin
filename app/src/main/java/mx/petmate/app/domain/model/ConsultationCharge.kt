package mx.petmate.app.domain.model

/** Como se pago. PetMate no procesa pagos: solo registra lo que el negocio cobro. */
enum class PaymentMethod(val apiValue: String) {
    Cash("Cash"),
    Transfer("Transfer");

    companion object {
        fun fromApi(value: String?): PaymentMethod? = entries.firstOrNull { it.apiValue == value }
    }
}

/** El cobro tal como se captura, antes de guardarlo (spec 014, T-005). */
data class ChargeCapture(
    val lines: List<ChargeLine> = emptyList(),
    val taxRate: TaxRate = TaxRate.Exempt,
    val paymentMethod: PaymentMethod? = null
)

/** El cobro guardado, con los montos que calculo el servidor. */
data class RecordedCharge(
    val lines: List<ChargeLine>,
    val taxRate: TaxRate,
    val paymentMethod: PaymentMethod?,
    val subtotal: Money,
    val tax: Money,
    val total: Money
)
