package mx.petmate.app.data.remote

import kotlinx.serialization.Serializable
import mx.petmate.app.data.remote.dto.ApiResponse
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

@Serializable
data class CheckTextRequestDto(val text: String)

/** El backend solo dice si el texto es aceptable: sin categorias, puntajes ni proveedor. */
@Serializable
data class CheckTextResponseDto(val approved: Boolean)

/** Moderacion de texto del backend de PetMate (spec 004, T-002). La app no habla con Azure ni guarda llaves. */
interface ModerationApiService {

    @POST("moderation/check-text")
    suspend fun checkText(
        @Header("Authorization") bearer: String,
        @Body body: CheckTextRequestDto
    ): ApiResponse<CheckTextResponseDto>
}
