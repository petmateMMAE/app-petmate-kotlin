package mx.petmate.app.data.repository

import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import mx.petmate.app.core.connectivity.ConnectivityObserver
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AiApiService
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.dto.AssistantAskRequestDto
import mx.petmate.app.data.remote.dto.AssistantConsentUpdateDto
import mx.petmate.app.data.remote.dto.toDomain
import mx.petmate.app.data.remote.dto.toDto
import mx.petmate.app.domain.model.AssistantConsent
import mx.petmate.app.domain.model.AssistantResult
import mx.petmate.app.domain.model.AssistantTurn
import mx.petmate.app.domain.model.GenerationRequest
import mx.petmate.app.domain.model.GenerationResult
import mx.petmate.app.domain.repository.AiRepository

/** No guarda ni registra preguntas o respuestas. Sin red no se llama al servidor. */
class AiRepositoryImpl @Inject constructor(
    private val api: AiApiService,
    private val caller: AuthorizedCaller,
    private val connectivity: ConnectivityObserver,
    private val dispatchers: DispatcherProvider
) : AiRepository {

    /** El backend no ofrece explicar recetas ni resumir historiales. */
    override suspend fun generate(request: GenerationRequest, forceRegenerate: Boolean): GenerationResult =
        GenerationResult.Unavailable

    override suspend fun getConsent(): AppResult<AssistantConsent> = online {
        caller.call { api.getConsent(it).data!!.toDomain() }
    }

    override suspend fun setConsent(accepted: Boolean): AppResult<AssistantConsent> = online {
        caller.call { api.updateConsent(it, AssistantConsentUpdateDto(accepted)).data!!.toDomain() }
    }

    override suspend fun ask(petId: String, question: String, history: List<AssistantTurn>): AssistantResult {
        val body = AssistantAskRequestDto(petId, question, history.map { it.toDto() }.ifEmpty { null })
        val result = online { caller.call { api.ask(it, body).data!!.toDomain() } }
        return when (result) {
            is AppResult.Success -> result.data
            is AppResult.Failure -> when (val error = result.error) {
                AppError.Network -> AssistantResult.Offline
                is AppError.Server -> when (error.code) {
                    FORBIDDEN -> AssistantResult.NoConsent
                    TOO_MANY -> AssistantResult.DailyLimit
                    else -> AssistantResult.Unavailable
                }
                else -> AssistantResult.Unavailable
            }
        }
    }

    private suspend fun <T> online(block: suspend () -> AppResult<T>): AppResult<T> = withContext(dispatchers.io) {
        if (connectivity.isOnline.first()) block() else AppResult.Failure(AppError.Network)
    }

    private companion object {
        const val FORBIDDEN = 403
        const val TOO_MANY = 429
    }
}
