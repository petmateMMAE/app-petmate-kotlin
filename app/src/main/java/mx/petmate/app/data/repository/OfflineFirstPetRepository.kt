package mx.petmate.app.data.repository

import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.result.onSuccess
import mx.petmate.app.data.local.CarnetRows
import mx.petmate.app.data.local.HealthDao
import mx.petmate.app.data.local.PetDao
import mx.petmate.app.data.local.toDomain
import mx.petmate.app.data.local.toEntity
import mx.petmate.app.data.sync.SyncOutbox
import mx.petmate.app.data.sync.TombstoneStore
import mx.petmate.app.domain.model.Allergy
import mx.petmate.app.domain.model.AllergyDraft
import mx.petmate.app.domain.model.AllergyKind
import mx.petmate.app.domain.model.Carnet
import mx.petmate.app.domain.model.Deworming
import mx.petmate.app.domain.model.DewormingDraft
import mx.petmate.app.domain.model.Pet
import mx.petmate.app.domain.model.PetDraft
import mx.petmate.app.domain.model.PetSpecies
import mx.petmate.app.domain.model.RecordOrigin
import mx.petmate.app.domain.model.Vaccine
import mx.petmate.app.domain.model.VaccineDraft
import mx.petmate.app.domain.model.WeightRecord
import mx.petmate.app.domain.repository.PetRepository
import mx.petmate.app.domain.sync.SyncAction
import mx.petmate.app.domain.sync.SyncEntityRef
import mx.petmate.app.domain.sync.SyncEntityType
import mx.petmate.app.domain.sync.SyncOperation
import mx.petmate.app.domain.sync.SyncPolicy

/**
 * Mascotas y carnet offline-first (spec 007, T-004; spec 008, T-005; constitucion P4).
 *
 * - **Lecturas:** salen de Room y no tocan la red (008, C-02). Lo nuevo del servidor entra con [refreshPets] y
 *   [refreshCarnet], que la pantalla llama al aparecer.
 * - **Aislamiento:** todo se guarda y se lee con el usuario de la sesion ([currentUserId]); dos cuentas en el
 *   mismo telefono no se mezclan (007, C-09). Sin sesion no se lee ni se guarda nada local.
 * - **Escrituras:** intentan primero [remote] y actualizan Room al confirmar. Si no hay red ([AppError.Network] o
 *   [AppError.Timeout]) y se entrego [outbox], guardan localmente segun [SyncPolicy], registran lapida al borrar
 *   ([tombstones]) y encolan la operacion para sincronizarla despues.
 */
class OfflineFirstPetRepository(
    private val remote: PetRepository,
    private val petDao: PetDao,
    private val healthDao: HealthDao,
    private val currentUserId: () -> String?,
    private val dispatchers: DispatcherProvider,
    private val now: () -> Long = System::currentTimeMillis,
    private val outbox: SyncOutbox? = null,
    private val tombstones: TombstoneStore? = null,
    private val newId: () -> String = { "local-${UUID.randomUUID()}" },
    /** Avisa que hay algo nuevo en la cola, para pedir una sincronizacion en cuanto haya red. */
    private val onQueued: () -> Unit = {},
) : PetRepository {

    // ---------------- Lecturas: solo Room ----------------

    override suspend fun getPets(): AppResult<List<Pet>> = local { owner ->
        AppResult.Success(petDao.getActive(owner).map { it.toDomain() })
    }

    /** Desde Room; si esa mascota aun no se ha bajado (por ejemplo, un enlace directo), se pide una vez y se guarda. */
    override suspend fun getPet(id: String): AppResult<Pet> {
        val cached: AppResult<Pet> = local { owner ->
            petDao.get(owner, id)?.let { AppResult.Success(it.toDomain()) } ?: notDownloaded()
        }
        return if (cached is AppResult.Success) cached else remote.getPet(id).onSuccess { savePet(it) }
    }

    override suspend fun getCarnet(petId: String): AppResult<Carnet> = local { owner ->
        if (healthDao.syncedAt(owner, petId) == null) notDownloaded() else AppResult.Success(readCarnet(owner, petId))
    }

    override fun observePets(): Flow<List<Pet>> {
        val owner = currentUserId() ?: return emptyFlow()
        return petDao.observeActive(owner).map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeCarnet(petId: String): Flow<Carnet> {
        val owner = currentUserId() ?: return emptyFlow()
        return healthDao.observeSync(owner, petId).filterNotNull().map { readCarnet(owner, petId) }
    }

    // ---------------- Refresco: red -> Room ----------------

    override suspend fun refreshPets(): AppResult<Unit> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        val rawPets = when (val result = remote.getPets()) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.data
        }
        val pets = tombstones?.filterDeleted(SyncEntityType.Pet, rawPets) { it.id } ?: rawPets
        withContext(dispatchers.io) { petDao.replaceAll(owner, pets.map { it.toEntity(owner, now()) }) }
        // Se bajan tambien los carnets para que la lista y cada carnet abran sin red. Si alguno falla, la lista
        // ya quedo guardada y ese carnet se intenta otra vez al abrirlo.
        coroutineScope { pets.map { pet -> async { refreshCarnet(pet.id) } }.awaitAll() }
        return AppResult.Success(Unit)
    }

    override suspend fun refreshCarnet(petId: String): AppResult<Unit> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        val carnet = when (val result = remote.getCarnet(petId)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.data
        }
        val vaccines = tombstones?.filterDeleted(SyncEntityType.Vaccine, carnet.vaccines) { it.id } ?: carnet.vaccines
        val dewormings = tombstones?.filterDeleted(SyncEntityType.Deworming, carnet.dewormings) { it.id }
            ?: carnet.dewormings
        val rows = CarnetRows(
            vaccines = vaccines.map { it.toEntity(owner, petId) },
            dewormings = dewormings.map { it.toEntity(owner, petId) },
            weights = carnet.weights.map { it.toEntity(owner, petId) },
            allergies = carnet.allergies.map { it.toEntity(owner, petId) },
        )
        withContext(dispatchers.io) { healthDao.replaceCarnet(owner, petId, rows, now()) }
        return AppResult.Success(Unit)
    }

    // ---------------- Escrituras: servidor, o local + cola offline ----------------

    override suspend fun createPet(draft: PetDraft): AppResult<Pet> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        val result = remote.createPet(draft)
        if (result is AppResult.Success) {
            savePet(result.data)
            return result
        }
        val failure = result as AppResult.Failure
        if (outbox == null || !failure.error.isOffline() || !SyncPolicy.allows(SyncEntityType.Pet, SyncAction.Create)) {
            return failure
        }
        val pet = Pet(
            id = newId(),
            name = draft.name.trim(),
            species = draft.species ?: PetSpecies.Dog,
            breed = draft.breed.trim().ifBlank { null },
            birthDate = draft.birthDate,
            sex = draft.sex,
        )
        withContext(dispatchers.io) { petDao.upsert(pet.toEntity(owner, now())) }
        queueOffline(
            type = SyncEntityType.Pet,
            id = pet.id,
            action = SyncAction.Create,
            payload = petPayload(draft),
        )
        return AppResult.Success(pet)
    }

    override suspend fun updatePet(id: String, draft: PetDraft): AppResult<Pet> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        val result = remote.updatePet(id, draft)
        if (result is AppResult.Success) {
            savePet(result.data)
            return result
        }
        val failure = result as AppResult.Failure
        if (outbox == null || !failure.error.isOffline() || !SyncPolicy.allows(SyncEntityType.Pet, SyncAction.Update)) {
            return failure
        }
        val existing = withContext(dispatchers.io) { petDao.get(owner, id) }
        val updated = Pet(
            id = id,
            name = draft.name.trim(),
            species = draft.species ?: existing?.let { PetSpecies.fromApi(it.species) } ?: PetSpecies.Dog,
            breed = draft.breed.trim().ifBlank { null },
            birthDate = draft.birthDate,
            sex = draft.sex,
            photoUrl = existing?.photoUrl,
        )
        withContext(dispatchers.io) { petDao.upsert(updated.toEntity(owner, now())) }
        queueOffline(
            type = SyncEntityType.Pet,
            id = id,
            action = SyncAction.Update,
            payload = petPayload(draft),
        )
        return AppResult.Success(updated)
    }

    override suspend fun deletePet(id: String): AppResult<Unit> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        // Deja de verse de inmediato; si el servidor falla sin modo cola, vuelve a aparecer.
        withContext(dispatchers.io) { petDao.setActive(owner, id, false) }
        val result = remote.deletePet(id)
        if (result is AppResult.Success) {
            withContext(dispatchers.io) {
                petDao.delete(owner, id)
                healthDao.clearPet(owner, id)
            }
            return result
        }
        val failure = result as AppResult.Failure
        if (outbox == null || !failure.error.isOffline() || !SyncPolicy.allows(SyncEntityType.Pet, SyncAction.Delete)) {
            withContext(dispatchers.io) { petDao.setActive(owner, id, true) }
            return failure
        }
        withContext(dispatchers.io) {
            petDao.delete(owner, id)
            healthDao.clearPet(owner, id)
        }
        tombstones?.remember(SyncEntityRef(SyncEntityType.Pet, id))
        queueOffline(type = SyncEntityType.Pet, id = id, action = SyncAction.Delete, payload = "")
        return AppResult.Success(Unit)
    }

    override suspend fun getQr(petId: String) = remote.getQr(petId)

    override suspend fun regenerateQr(petId: String) = remote.regenerateQr(petId)

    override suspend fun addVaccine(petId: String, draft: VaccineDraft): AppResult<Vaccine> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        val result = remote.addVaccine(petId, draft)
        if (result is AppResult.Success) {
            carnetWrite(petId) { healthDao.upsertVaccines(listOf(result.data.toEntity(it, petId))) }
            return result
        }
        val failure = result as AppResult.Failure
        val canQueue = outbox != null &&
            failure.error.isOffline() &&
            SyncPolicy.allows(SyncEntityType.Vaccine, SyncAction.Create)
        if (!canQueue) return failure

        val saved = Vaccine(
            id = newId(),
            name = draft.name.trim(),
            appliedOn = draft.appliedOn,
            batch = draft.batch.trim().ifBlank { null },
            appliedBy = draft.appliedBy.trim().ifBlank { null },
            nextDoseOn = draft.nextDoseOn?.trim()?.ifBlank { null },
            origin = RecordOrigin.Owner,
        )
        withContext(dispatchers.io) {
            healthDao.upsertVaccines(listOf(saved.toEntity(owner, petId)))
            if (healthDao.syncedAt(owner, petId) != null) healthDao.touch(owner, petId, now())
        }
        queueOffline(
            type = SyncEntityType.Vaccine,
            id = saved.id,
            action = SyncAction.Create,
            payload = buildJsonObject {
                put("petId", petId)
                put("name", saved.name)
                put("appliedOn", saved.appliedOn)
                saved.batch?.let { put("batch", it) }
                saved.appliedBy?.let { put("appliedBy", it) }
                saved.nextDoseOn?.let { put("nextDoseOn", it) }
            }.toString(),
            parentPetId = petId,
        )
        return AppResult.Success(saved)
    }

    override suspend fun deleteVaccine(id: String): AppResult<Unit> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        val result = remote.deleteVaccine(id)
        if (result is AppResult.Success) {
            withContext(dispatchers.io) { healthDao.deleteVaccine(owner, id) }
            return result
        }
        val failure = result as AppResult.Failure
        val canQueue = outbox != null &&
            failure.error.isOffline() &&
            SyncPolicy.allows(SyncEntityType.Vaccine, SyncAction.Delete)
        if (!canQueue) return failure

        withContext(dispatchers.io) { healthDao.deleteVaccine(owner, id) }
        tombstones?.remember(SyncEntityRef(SyncEntityType.Vaccine, id))
        queueOffline(type = SyncEntityType.Vaccine, id = id, action = SyncAction.Delete, payload = "")
        return AppResult.Success(Unit)
    }

    override suspend fun addDeworming(petId: String, draft: DewormingDraft): AppResult<Deworming> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        val result = remote.addDeworming(petId, draft)
        if (result is AppResult.Success) {
            carnetWrite(petId) { healthDao.upsertDewormings(listOf(result.data.toEntity(it, petId))) }
            return result
        }
        val failure = result as AppResult.Failure
        val canQueue = outbox != null &&
            failure.error.isOffline() &&
            SyncPolicy.allows(SyncEntityType.Deworming, SyncAction.Create)
        if (!canQueue) return failure

        val saved = Deworming(
            id = newId(),
            product = draft.product.trim(),
            appliedOn = draft.appliedOn,
            type = draft.type,
            appliedBy = draft.appliedBy.trim().ifBlank { null },
            nextOn = draft.nextOn?.trim()?.ifBlank { null },
            origin = RecordOrigin.Owner,
        )
        withContext(dispatchers.io) {
            healthDao.upsertDewormings(listOf(saved.toEntity(owner, petId)))
            if (healthDao.syncedAt(owner, petId) != null) healthDao.touch(owner, petId, now())
        }
        queueOffline(
            type = SyncEntityType.Deworming,
            id = saved.id,
            action = SyncAction.Create,
            payload = buildJsonObject {
                put("petId", petId)
                put("product", saved.product)
                put("appliedOn", saved.appliedOn)
                put("type", draft.type.apiValue)
                saved.appliedBy?.let { put("appliedBy", it) }
                saved.nextOn?.let { put("nextOn", it) }
            }.toString(),
            parentPetId = petId,
        )
        return AppResult.Success(saved)
    }

    override suspend fun deleteDeworming(id: String): AppResult<Unit> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        val result = remote.deleteDeworming(id)
        if (result is AppResult.Success) {
            withContext(dispatchers.io) { healthDao.deleteDeworming(owner, id) }
            return result
        }
        val failure = result as AppResult.Failure
        val canQueue = outbox != null &&
            failure.error.isOffline() &&
            SyncPolicy.allows(SyncEntityType.Deworming, SyncAction.Delete)
        if (!canQueue) return failure

        withContext(dispatchers.io) { healthDao.deleteDeworming(owner, id) }
        tombstones?.remember(SyncEntityRef(SyncEntityType.Deworming, id))
        queueOffline(type = SyncEntityType.Deworming, id = id, action = SyncAction.Delete, payload = "")
        return AppResult.Success(Unit)
    }

    override suspend fun addWeight(petId: String, measuredOn: String, kilograms: Double): AppResult<WeightRecord> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        val result = remote.addWeight(petId, measuredOn, kilograms)
        if (result is AppResult.Success) {
            carnetWrite(petId) { healthDao.upsertWeights(listOf(result.data.toEntity(it, petId))) }
            return result
        }
        val failure = result as AppResult.Failure
        val canQueue = outbox != null &&
            failure.error.isOffline() &&
            SyncPolicy.allows(SyncEntityType.Weight, SyncAction.Create)
        if (!canQueue) return failure

        val saved = WeightRecord(
            id = newId(),
            measuredOn = measuredOn,
            kilograms = kilograms,
            origin = RecordOrigin.Owner,
        )
        withContext(dispatchers.io) {
            healthDao.upsertWeights(listOf(saved.toEntity(owner, petId)))
            if (healthDao.syncedAt(owner, petId) != null) healthDao.touch(owner, petId, now())
        }
        queueOffline(
            type = SyncEntityType.Weight,
            id = saved.id,
            action = SyncAction.Create,
            payload = buildJsonObject {
                put("petId", petId)
                put("measuredOn", measuredOn)
                put("kilograms", kilograms)
            }.toString(),
            parentPetId = petId,
        )
        return AppResult.Success(saved)
    }

    override suspend fun addAllergy(petId: String, draft: AllergyDraft): AppResult<Allergy> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        val result = remote.addAllergy(petId, draft)
        if (result is AppResult.Success) {
            saveAllergy(petId, result.data)
            return result
        }
        val failure = result as AppResult.Failure
        val syncType = syncTypeFor(draft.kind)
        val canQueue = outbox != null &&
            failure.error.isOffline() &&
            SyncPolicy.allows(syncType, SyncAction.Create)
        if (!canQueue) return failure

        val saved = Allergy(
            id = newId(),
            name = draft.name.trim(),
            kind = draft.kind,
            notes = draft.notes.trim().ifBlank { null },
            active = draft.active,
            origin = RecordOrigin.Owner,
        )
        withContext(dispatchers.io) {
            healthDao.upsertAllergies(listOf(saved.toEntity(owner, petId)))
            if (healthDao.syncedAt(owner, petId) != null) healthDao.touch(owner, petId, now())
        }
        queueOffline(
            type = syncType,
            id = saved.id,
            action = SyncAction.Create,
            payload = allergyPayload(petId, draft),
            parentPetId = petId,
        )
        return AppResult.Success(saved)
    }

    override suspend fun deleteAllergy(id: String): AppResult<Unit> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        val result = remote.deleteAllergy(id)
        if (result is AppResult.Success) {
            // Con lo que ya ofrece el DAO: se reescriben las alergias de esa mascota sin la borrada.
            withContext(dispatchers.io) {
                val petId = healthDao.petOfAllergy(owner, id) ?: return@withContext
                val kept = healthDao.allergies(owner, petId).filterNot { it.id == id }
                healthDao.clearAllergies(owner, petId)
                healthDao.upsertAllergies(kept)
                if (healthDao.syncedAt(owner, petId) != null) healthDao.touch(owner, petId, now())
            }
        }
        return result
    }

    override suspend fun updateAllergy(id: String, draft: AllergyDraft): AppResult<Allergy> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        val result = remote.updateAllergy(id, draft)
        if (result is AppResult.Success) {
            val petId = withContext(dispatchers.io) { healthDao.petOfAllergy(owner, id) } ?: return result
            saveAllergy(petId, result.data)
            return result
        }
        val failure = result as AppResult.Failure
        val syncType = syncTypeFor(draft.kind)
        val canQueue = outbox != null &&
            failure.error.isOffline() &&
            SyncPolicy.allows(syncType, SyncAction.Update)
        if (!canQueue) return failure

        val petId = withContext(dispatchers.io) { healthDao.petOfAllergy(owner, id) }
        val updated = Allergy(
            id = id,
            name = draft.name.trim(),
            kind = draft.kind,
            notes = draft.notes.trim().ifBlank { null },
            active = draft.active,
            origin = RecordOrigin.Owner,
        )
        if (petId != null) {
            withContext(dispatchers.io) {
                healthDao.upsertAllergies(listOf(updated.toEntity(owner, petId)))
                if (healthDao.syncedAt(owner, petId) != null) healthDao.touch(owner, petId, now())
            }
        }
        queueOffline(
            type = syncType,
            id = id,
            action = SyncAction.Update,
            payload = allergyPayload(petId, draft),
            parentPetId = petId,
        )
        return AppResult.Success(updated)
    }

    // ---------------- Auxiliares ----------------

    private suspend fun <T> local(read: suspend (owner: String) -> AppResult<T>): AppResult<T> {
        val owner = currentUserId() ?: return AppResult.Failure(AppError.Unauthorized)
        return withContext(dispatchers.io) { read(owner) }
    }

    /** Nunca se descargo: sin conexion es el mismo error que antes, para que la pantalla muestre su aviso. */
    private fun <T> notDownloaded(): AppResult<T> = AppResult.Failure(AppError.Network)

    private suspend fun readCarnet(owner: String, petId: String): Carnet {
        val rows = withContext(dispatchers.io) { healthDao.carnet(owner, petId) }
        return Carnet(
            vaccines = rows.vaccines.map { it.toDomain() },
            dewormings = rows.dewormings.map { it.toDomain() },
            weights = rows.weights.map { it.toDomain() },
            allergies = rows.allergies.map { it.toDomain() },
        )
    }

    private suspend fun savePet(pet: Pet) = ownerWrite { owner -> petDao.upsert(pet.toEntity(owner, now())) }

    private suspend fun saveAllergy(petId: String, allergy: Allergy) =
        carnetWrite(petId) { healthDao.upsertAllergies(listOf(allergy.toEntity(it, petId))) }

    private suspend fun ownerWrite(write: suspend (owner: String) -> Unit) {
        val owner = currentUserId() ?: return
        withContext(dispatchers.io) { write(owner) }
    }

    /** Guarda un registro del carnet y avisa a quien observa ese carnet. */
    private suspend fun carnetWrite(petId: String, write: suspend (owner: String) -> Unit) = ownerWrite { owner ->
        write(owner)
        if (healthDao.syncedAt(owner, petId) != null) healthDao.touch(owner, petId, now())
    }

    private suspend fun queueOffline(
        type: SyncEntityType,
        id: String,
        action: SyncAction,
        payload: String,
        parentPetId: String? = null,
    ) {
        val queue = outbox ?: return
        val parentRef = parentPetId?.let { SyncEntityRef(SyncEntityType.Pet, it) }
        queue.enqueue(
            SyncOperation(
                target = SyncEntityRef(type, id),
                action = action,
                payload = payload,
                dependsOn = parentRef,
                createdAtMillis = now(),
            ),
        )
        onQueued()
    }

    private fun AppError.isOffline(): Boolean = this == AppError.Network || this == AppError.Timeout

    private fun syncTypeFor(kind: AllergyKind): SyncEntityType = when (kind) {
        AllergyKind.Allergy -> SyncEntityType.Allergy
        AllergyKind.Condition -> SyncEntityType.Condition
    }

    private fun petPayload(draft: PetDraft): String = buildJsonObject {
        put("name", draft.name.trim())
        draft.species?.let { put("species", it.apiValue) }
        if (draft.breed.isNotBlank()) put("breed", draft.breed.trim())
        draft.birthDate?.let { put("birthDate", it) }
        put("sex", draft.sex.apiValue)
    }.toString()

    private fun allergyPayload(petId: String?, draft: AllergyDraft): String = buildJsonObject {
        petId?.let { put("petId", it) }
        put("name", draft.name.trim())
        put("kind", draft.kind.apiValue)
        if (draft.notes.isNotBlank()) put("notes", draft.notes.trim())
        put("active", draft.active)
    }.toString()
}
