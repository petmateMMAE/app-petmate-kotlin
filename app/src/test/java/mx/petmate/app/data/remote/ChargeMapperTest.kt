package mx.petmate.app.data.remote

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import mx.petmate.app.data.remote.dto.ChargeResponseDto
import mx.petmate.app.domain.model.ChargeCapture
import mx.petmate.app.domain.model.ChargeLine
import mx.petmate.app.domain.model.ChargeType
import mx.petmate.app.domain.model.Money
import mx.petmate.app.domain.model.PaymentMethod
import mx.petmate.app.domain.model.TaxRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** El cobro viaja en centavos enteros y los totales son los del servidor (spec 014, T-013). */
class ChargeMapperTest {

    private val line = ChargeLine("Consulta", ChargeType.Service, Money(35050), 2)

    @Test
    fun `el cuerpo lleva centavos, tipo, tasa y forma de pago`() {
        val dto = ChargeCapture(listOf(line), TaxRate(1600), PaymentMethod.Transfer).toDto()!!

        assertEquals(
            "{\"lines\":[{\"concept\":\"Consulta\",\"kind\":\"Service\",\"unitPriceCents\":35050," +
                "\"quantity\":2}],\"taxBasisPoints\":1600,\"paymentMethod\":\"Transfer\"}",
            Json.encodeToString(dto)
        )
    }

    @Test
    fun `sin renglones o sin forma de pago no se manda cobro`() {
        assertNull(ChargeCapture(listOf(line)).toDto())
        assertNull(ChargeCapture(paymentMethod = PaymentMethod.Cash).toDto())
    }

    @Test
    fun `la respuesta conserva los montos del servidor`() {
        val json = "{\"lines\":[],\"taxBasisPoints\":1600,\"paymentMethod\":\"Cash\"," +
            "\"subtotalCents\":100,\"taxCents\":16,\"totalCents\":116}"

        val charge = Json.decodeFromString<ChargeResponseDto>(json).toDomain()

        assertEquals(Money(116), charge.total)
        assertEquals(PaymentMethod.Cash, charge.paymentMethod)
    }
}
