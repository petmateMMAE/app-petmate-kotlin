package mx.petmate.app.data.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.core.result.map
import mx.petmate.app.domain.model.AllergyDraft
import mx.petmate.app.domain.model.AllergyKind
import mx.petmate.app.domain.model.DewormingDraft
import mx.petmate.app.domain.model.DewormingType
import mx.petmate.app.domain.model.PetDraft
import mx.petmate.app.domain.model.PetSex
import mx.petmate.app.domain.model.PetSpecies
import mx.petmate.app.domain.model.VaccineDraft
import mx.petmate.app.domain.repository.PetRepository
import mx.petmate.app.domain.sync.SyncAction
import mx.petmate.app.domain.sync.SyncEntityType

/**
 * Convierte una operacion guardada en la cola en la llamada real al servidor (spec 005; D-02: una sola cola).
 *
 * Usa el repositorio de red, no el offline-first: lo que se manda aqui ya salio de la cola y no debe volver a
 * encolarse si falla. Devuelve el id que asigno el servidor cuando la operacion CREO algo, para que el ejecutor
 * reemplace el id local; `null` cuando no hay id nuevo que registrar.
 */
class PetSyncSender(private val remote: PetRepository, private val json: Json = Json) {

    suspend fun send(item: QueuedOperation): AppResult<String?> {
        val operation = item.operation
        val id = operation.target.id
        val body = operation.payload.takeIf { it.isNotBlank() }?.let { json.parseToJsonElement(it).jsonObject }

        return when (operation.target.type) {
            SyncEntityType.Pet -> when (operation.action) {
                SyncAction.Create -> remote.createPet(body.petDraft()).map { it.id }
                SyncAction.Update -> remote.updatePet(id, body.petDraft()).map { null }
                SyncAction.Delete -> ifRemote(id) { remote.deletePet(id).map { null } }
            }

            SyncEntityType.Vaccine -> when (operation.action) {
                SyncAction.Create -> remote.addVaccine(body.text("petId"), body.vaccineDraft()).map { it.id }
                SyncAction.Delete -> ifRemote(id) { remote.deleteVaccine(id).map { null } }
                SyncAction.Update -> unsupported()
            }

            SyncEntityType.Deworming -> when (operation.action) {
                SyncAction.Create -> remote.addDeworming(body.text("petId"), body.dewormingDraft()).map { it.id }
                SyncAction.Delete -> ifRemote(id) { remote.deleteDeworming(id).map { null } }
                SyncAction.Update -> unsupported()
            }

            SyncEntityType.Weight -> when (operation.action) {
                SyncAction.Create -> remote.addWeight(
                    body.text("petId"),
                    body.text("measuredOn"),
                    body!!.getValue("kilograms").jsonPrimitive.double,
                ).map { it.id }
                else -> unsupported()
            }

            SyncEntityType.Allergy, SyncEntityType.Condition -> when (operation.action) {
                SyncAction.Create -> remote.addAllergy(body.text("petId"), body.allergyDraft()).map { it.id }
                SyncAction.Update -> remote.updateAllergy(id, body.allergyDraft()).map { null }
                SyncAction.Delete -> unsupported()
            }

            // Las envia AttachmentSender.
            SyncEntityType.PetPhoto, SyncEntityType.ChatMessage -> unsupported()
        }
    }

    /** Algo creado sin red y borrado antes de sincronizar nunca llego al servidor: no hay nada que borrar alla. */
    private suspend fun ifRemote(id: String, call: suspend () -> AppResult<String?>): AppResult<String?> =
        if (id.startsWith(LOCAL_PREFIX)) AppResult.Success(null) else call()

    private fun unsupported(): AppResult<String?> = AppResult.Failure(AppError.Server(UNSUPPORTED))

    private fun JsonObject?.text(key: String): String = this!!.getValue(key).jsonPrimitive.content

    private fun JsonObject?.optional(key: String): String? = this?.get(key)?.jsonPrimitive?.content

    private fun JsonObject?.petDraft() = PetDraft(
        name = text("name"),
        species = optional("species")?.let { PetSpecies.fromApi(it) },
        breed = optional("breed").orEmpty(),
        birthDate = optional("birthDate"),
        sex = PetSex.fromApi(optional("sex")),
    )

    private fun JsonObject?.vaccineDraft() = VaccineDraft(
        name = text("name"),
        appliedOn = text("appliedOn"),
        batch = optional("batch").orEmpty(),
        appliedBy = optional("appliedBy").orEmpty(),
        nextDoseOn = optional("nextDoseOn"),
    )

    private fun JsonObject?.dewormingDraft() = DewormingDraft(
        product = text("product"),
        appliedOn = text("appliedOn"),
        type = DewormingType.fromApi(optional("type")) ?: DewormingType.Internal,
        appliedBy = optional("appliedBy").orEmpty(),
        nextOn = optional("nextOn"),
    )

    private fun JsonObject?.allergyDraft() = AllergyDraft(
        name = text("name"),
        kind = AllergyKind.fromApi(optional("kind")),
        notes = optional("notes").orEmpty(),
        active = this?.get("active")?.jsonPrimitive?.boolean ?: true,
    )

    companion object {
        /** Prefijo de los ids que genera la app antes de que el servidor asigne uno (`OfflineFirstPetRepository`). */
        const val LOCAL_PREFIX = "local-"

        /** Codigo 4xx propio: la operacion no existe en el contrato; es permanente, no se reintenta. */
        private const val UNSUPPORTED = 400
    }
}
