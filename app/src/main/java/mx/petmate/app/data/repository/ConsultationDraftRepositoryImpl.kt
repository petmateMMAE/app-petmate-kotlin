package mx.petmate.app.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.log.Logger
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.local.dao.ConsultationDraftDao
import mx.petmate.app.data.local.entity.ConsultationDraftEntity
import mx.petmate.app.data.local.entity.DraftChargeJson
import mx.petmate.app.data.local.entity.DraftChargeLineJson
import mx.petmate.app.data.local.entity.DraftContentJson
import mx.petmate.app.data.local.entity.DraftMedicationJson
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.model.ChargeCapture
import mx.petmate.app.domain.model.ChargeLine
import mx.petmate.app.domain.model.ChargeType
import mx.petmate.app.domain.model.ConsultationDraft
import mx.petmate.app.domain.model.MedicationDraft
import mx.petmate.app.domain.model.Money
import mx.petmate.app.domain.model.PaymentMethod
import mx.petmate.app.domain.model.TaxRate
import mx.petmate.app.domain.repository.ConsultationDraftRepository

/**
 * Borrador de consulta guardado solo en el telefono (spec 014, T-004, D-05).
 *
 * El `ownerId` sale de la sesion y nunca de quien llama, asi que una pantalla no puede leer ni
 * escribir el borrador de otra cuenta aunque se equivoque.
 *
 * Si no hay sesion se devuelve [AppError.Unauthorized] en vez de guardar con un dueno vacio: un
 * borrador sin dueno lo veria la siguiente cuenta que entrara en el telefono.
 */
class ConsultationDraftRepositoryImpl(
    private val dao: ConsultationDraftDao,
    private val sessionStore: SessionStore,
    private val dispatchers: DispatcherProvider,
    private val json: Json,
    private val logger: Logger,
    private val now: () -> Long = System::currentTimeMillis
) : ConsultationDraftRepository {

    override suspend fun save(draft: ConsultationDraft): AppResult<Unit> = conDueno { owner ->
        dao.upsert(draft.toEntity(owner, now()))
        AppResult.Success(Unit)
    }

    override suspend fun get(petId: String): AppResult<ConsultationDraft?> = conDueno { owner ->
        AppResult.Success(dao.get(owner, petId)?.toDomain())
    }

    override fun observe(petId: String): Flow<ConsultationDraft?> {
        val owner = ownerId() ?: return emptyFlow()
        return dao.observe(owner, petId).map { it?.toDomain() }
    }

    override suspend fun getAll(): AppResult<List<ConsultationDraft>> = conDueno { owner ->
        AppResult.Success(dao.getAll(owner).map { it.toDomain() })
    }

    override suspend fun delete(petId: String): AppResult<Unit> = conDueno { owner ->
        dao.delete(owner, petId)
        AppResult.Success(Unit)
    }

    private fun ownerId(): String? = sessionStore.readUser()?.id

    /** Resuelve el dueno y corre [bloque] en E/S, traduciendo cualquier falla a [AppError]. */
    private suspend fun <T> conDueno(bloque: suspend (String) -> AppResult<T>): AppResult<T> {
        val owner = ownerId() ?: return AppResult.Failure(AppError.Unauthorized)
        return withContext(dispatchers.io) {
            runCatching { bloque(owner) }.getOrElse { error ->
                // No se registra el contenido del borrador: lleva diagnostico y peso de la mascota.
                logger.error(TAG, "Fallo la base local del borrador de consulta", error)
                AppResult.Failure(AppError.Unknown(error))
            }
        }
    }

    private fun ConsultationDraft.toEntity(owner: String, savedAt: Long) = ConsultationDraftEntity(
        ownerId = owner,
        petId = petId,
        reason = reason,
        diagnosis = diagnosis,
        weightKg = weightKg,
        medicationsJson = contentJson(),
        savedAtMillis = savedAt
    )

    private fun ConsultationDraft.contentJson(): String {
        val rows = medications.map { DraftMedicationJson(it.name, it.dose, it.frequency, it.duration, it.instructions) }
        val capture = charge ?: return json.encodeToString(rows)
        val lines = capture.lines.map { DraftChargeLineJson(it.concept, it.type.name, it.unitPrice.cents, it.quantity) }
        val stored = DraftChargeJson(lines, capture.taxRate.basisPoints, capture.paymentMethod?.apiValue)
        return json.encodeToString(DraftContentJson(rows, stored))
    }

    private fun ConsultationDraftEntity.toDomain(): ConsultationDraft {
        val content = if (medicationsJson.startsWith("{")) decode<DraftContentJson>(medicationsJson) else null
        val rows = content?.medications
            ?: if (medicationsJson.startsWith("{")) emptyList() else decode(medicationsJson) ?: emptyList()
        return ConsultationDraft(
            petId = petId,
            reason = reason,
            diagnosis = diagnosis,
            weightKg = weightKg,
            medications = rows.map { MedicationDraft(it.name, it.dose, it.frequency, it.duration, it.instructions) },
            charge = content?.charge?.toCapture()
        )
    }

    private fun DraftChargeJson.toCapture() = ChargeCapture(
        lines = lines.mapNotNull { line ->
            val type = ChargeType.entries.firstOrNull { it.name == line.type } ?: return@mapNotNull null
            ChargeLine(line.concept, type, Money(line.cents), line.quantity)
        },
        taxRate = TaxRate.ofBasisPoints(taxBasisPoints) ?: TaxRate.Exempt,
        paymentMethod = PaymentMethod.fromApi(paymentMethod)
    )

    /**
     * Un JSON ilegible devuelve null en lugar de tronar: perder parte del borrador es molesto; que la pantalla no
     * abra es peor.
     */
    private inline fun <reified R> decode(raw: String): R? = runCatching { json.decodeFromString<R>(raw) }
        .onFailure { logger.error(TAG, "El borrador traia contenido ilegible", it) }
        .getOrNull()

    private companion object {
        const val TAG = "ConsultationDraft"
    }
}
