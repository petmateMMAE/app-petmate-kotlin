package mx.petmate.app.data.moderation

import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationVerdict

/** Doble de pruebas: aprueba todo salvo que se le pida otro veredicto. Cuenta cuantas veces se le pregunto. */
class ApprovingGateway(var verdict: ModerationVerdict = ModerationVerdict.Approved) : ModerationGateway {
    var calls = 0
        private set

    override suspend fun moderateText(text: String) = verdict.also { calls++ }
    override suspend fun moderateImage(bytes: ByteArray, mimeType: String) = verdict.also { calls++ }
    override suspend fun moderateVideo(bytes: ByteArray, mimeType: String) = verdict.also { calls++ }
}
