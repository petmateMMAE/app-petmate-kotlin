package mx.petmate.app.domain.model

/** Consentimiento para enviar datos de las mascotas al proveedor de IA (backend pm-170). */
data class AssistantConsent(val accepted: Boolean, val updatedAtUtc: String?)

/** Un turno de la conversacion. Vive solo en memoria. */
data class AssistantTurn(val fromUser: Boolean, val content: String) {
    override fun toString(): String = "AssistantTurn(fromUser=$fromUser)"
}

/** Que paso al preguntar al asistente. */
sealed interface AssistantResult {
    class Answer(val answer: String, val disclaimer: String) : AssistantResult

    data object NoConsent : AssistantResult

    data object DailyLimit : AssistantResult

    /** Apagado, sin modelo o cualquier otro fallo del servidor. */
    data object Unavailable : AssistantResult

    data object Offline : AssistantResult
}
