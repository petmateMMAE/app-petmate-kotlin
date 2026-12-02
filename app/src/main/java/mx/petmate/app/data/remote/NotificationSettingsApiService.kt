package mx.petmate.app.data.remote

import kotlinx.serialization.Serializable
import mx.petmate.app.data.remote.dto.ApiResponse
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PUT

/**
 * Preferencias de notificacion guardadas en el servidor (spec 006, T-008; Q-02 resuelta el 27/11/2026).
 *
 * Verificado contra `openapi/openapi.json` del backend ya desplegado:
 * - `GET notification-settings/get`
 * - **`PUT` (no POST)** `notification-settings/update`
 *
 * El `PUT` esta escrito tal como lo declara el contrato; mandarlo como POST devuelve 405.
 */
interface NotificationSettingsApiService {

    @GET("notification-settings/get")
    suspend fun get(
        @Header("Authorization") authorization: String,
    ): ApiResponse<NotificationSettingsDto>

    @PUT("notification-settings/update")
    suspend fun update(
        @Header("Authorization") authorization: String,
        @Body body: NotificationSettingsDto,
    ): ApiResponse<NotificationSettingsDto>
}

/**
 * Preferencias como las nombra el servidor.
 *
 * **Los nombres no son los de la app y por eso existe este DTO.** El servidor habla de `vaccines`,
 * `reviews`, `chat` y `followups`; la app tiene las categorias `health`, `followup`, `chat`, `news`
 * y `security`. La traduccion vive en `NotificationSettingsMapper` y no aqui, para que este archivo
 * sea solo el contrato y se pueda comparar linea por linea contra el OpenAPI.
 *
 * Todos los campos son obligatorios en el contrato (`required`), asi que ninguno lleva valor por
 * omision: kotlinx no serializa los valores por omision y el servidor rechazaria el cuerpo
 * incompleto.
 */
@Serializable
data class NotificationSettingsDto(
    val vaccines: Boolean,
    val reviews: Boolean,
    val chat: Boolean,
    val followups: Boolean,
    /** El servidor lo declara como texto libre, no como un conjunto cerrado. */
    val sound: String,
    /** Dias de anticipacion del recordatorio de salud. */
    val reminderDaysBefore: Int,
)
