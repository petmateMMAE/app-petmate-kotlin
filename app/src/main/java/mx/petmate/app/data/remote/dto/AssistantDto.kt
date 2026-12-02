package mx.petmate.app.data.remote.dto

import kotlinx.serialization.Serializable
import mx.petmate.app.domain.model.AssistantConsent
import mx.petmate.app.domain.model.AssistantResult
import mx.petmate.app.domain.model.AssistantTurn

/** Contrato del asistente (pm-170 y pm-173). El backend rechaza campos desconocidos. */
@Serializable
data class AssistantConsentDto(val accepted: Boolean, val updatedAtUtc: String? = null)

@Serializable
data class AssistantConsentUpdateDto(val accepted: Boolean)

@Serializable
data class AssistantTurnDto(val role: String, val content: String)

@Serializable
data class AssistantAskRequestDto(val petId: String, val question: String, val history: List<AssistantTurnDto>? = null)

@Serializable
data class AssistantAskResponseDto(val answer: String, val disclaimer: String)

fun AssistantConsentDto.toDomain() = AssistantConsent(accepted, updatedAtUtc)

fun AssistantTurn.toDto() = AssistantTurnDto(role = if (fromUser) "user" else "assistant", content = content)

fun AssistantAskResponseDto.toDomain() = AssistantResult.Answer(answer, disclaimer)
