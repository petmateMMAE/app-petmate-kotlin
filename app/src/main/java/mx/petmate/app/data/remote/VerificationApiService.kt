package mx.petmate.app.data.remote

import kotlinx.serialization.json.JsonElement
import mx.petmate.app.data.remote.dto.ApiResponse
import mx.petmate.app.data.remote.dto.VerifyEmailRequestDto
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

/**
 * Verificacion de correo (spec 002, T-003). Contrato: `pm-178` del backend.
 *
 * - `users/me/resend-verification`: sin cuerpo; 200, 401, 429 (3 envios cada 15 minutos).
 * - `users/me/verify-email`: `{ code }`; 200, 400 (codigo incorrecto, vencido o usado), 401,
 *   429 (5 intentos cada 15 minutos).
 */
interface VerificationApiService {

    @POST("users/me/resend-verification")
    suspend fun resend(@Header("Authorization") authorization: String): ApiResponse<JsonElement>

    @POST("users/me/verify-email")
    suspend fun verify(
        @Header("Authorization") authorization: String,
        @Body body: VerifyEmailRequestDto
    ): ApiResponse<JsonElement>
}
