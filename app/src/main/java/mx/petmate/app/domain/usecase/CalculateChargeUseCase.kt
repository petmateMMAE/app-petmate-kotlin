package mx.petmate.app.domain.usecase

import mx.petmate.app.domain.model.ChargeLine
import mx.petmate.app.domain.model.ChargeSummary
import mx.petmate.app.domain.model.TaxRate

/** El unico lugar donde se arma el total en vivo (spec 014, T-010). El que se guarda lo calcula el servidor. */
class CalculateChargeUseCase {
    operator fun invoke(lines: List<ChargeLine>, taxRate: TaxRate): ChargeSummary = ChargeSummary(lines, taxRate)
}
