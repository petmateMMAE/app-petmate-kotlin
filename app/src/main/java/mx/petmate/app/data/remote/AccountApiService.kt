package mx.petmate.app.data.remote

import kotlinx.serialization.json.JsonElement
import mx.petmate.app.data.remote.dto.ApiResponse
import mx.petmate.app.data.remote.dto.DeleteAccountRequestDto
import retrofit2.http.Body
import retrofit2.http.HTTP
import retrofit2.http.Header

/**
 * Baja definitiva de la cuenta (spec 017, T-002).
 *
 * Contrato: `DELETE /api/v1/users/me/delete` en openapi.json del repositorio backend.
 * Codigos, tal como los documenta UsersController.DeleteMine:
 *
 * - 200: la cuenta y todo lo que cuelga de ella quedaron borrados.
 * - 400: la contrasena viene vacia o el cuerpo trae campos de sobra.
 * - 401: el access token vencio. Lo renueva [AuthorizedCaller] y reintenta una vez.
 * - 403: la contrasena no coincide y NO se borro nada. El backend eligio 403 a proposito
 *   ("no 401, para que la app no lo confunda con una sesion vencida"), asi que la sesion sigue viva.
 * - 429: bloqueo temporal por usuario. La regla del backend es 5 intentos cada 15 minutos.
 *
 * Se usa @HTTP y no @DELETE porque Retrofit no acepta cuerpo en @DELETE.
 */
interface AccountApiService {

    @HTTP(method = "DELETE", path = "users/me/delete", hasBody = true)
    suspend fun deleteAccount(
        @Header("Authorization") authorization: String,
        @Body body: DeleteAccountRequestDto,
    ): ApiResponse<JsonElement>
}
