package mx.petmate.app.data.remote

import mx.petmate.app.data.remote.dto.ApiResponse
import mx.petmate.app.data.remote.dto.AssistantAskRequestDto
import mx.petmate.app.data.remote.dto.AssistantAskResponseDto
import mx.petmate.app.data.remote.dto.AssistantConsentDto
import mx.petmate.app.data.remote.dto.AssistantConsentUpdateDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT

/** Asistente sobre una mascota propia. Solo habla con el backend de PetMate. */
interface AiApiService {

    @GET("assistant-consent/get")
    suspend fun getConsent(@Header("Authorization") bearer: String): ApiResponse<AssistantConsentDto>

    @PUT("assistant-consent/update")
    suspend fun updateConsent(
        @Header("Authorization") bearer: String,
        @Body body: AssistantConsentUpdateDto
    ): ApiResponse<AssistantConsentDto>

    @POST("assistant/ask")
    suspend fun ask(
        @Header("Authorization") bearer: String,
        @Body body: AssistantAskRequestDto
    ): ApiResponse<AssistantAskResponseDto>
}
