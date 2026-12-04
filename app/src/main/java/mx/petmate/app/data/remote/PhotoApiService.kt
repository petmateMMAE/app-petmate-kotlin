package mx.petmate.app.data.remote

import kotlinx.serialization.Serializable
import mx.petmate.app.data.remote.dto.ApiResponse
import mx.petmate.app.data.remote.dto.MessageDto
import mx.petmate.app.data.remote.dto.MessagePhotoDto
import okhttp3.MultipartBody
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

@Serializable
data class SignedPetPhotoDto(val url: String)

/** Foto del local (pm-111): la URL es publica, sale en el perfil del negocio y en el mapa. */
@Serializable
data class BusinessPhotoDto(val photoUrl: String)

/** Endpoints de fotos (pm-080, pm-081 y pm-146). */
interface PhotoApiService {

    @Multipart
    @POST("pets/upload-photo/{id}")
    suspend fun uploadPetPhoto(
        @Header("Authorization") bearer: String,
        @Path("id") petId: String,
        @Part file: MultipartBody.Part
    ): ApiResponse<SignedPetPhotoDto>

    @Multipart
    @POST("businesses/upload-photo")
    suspend fun uploadBusinessPhoto(
        @Header("Authorization") bearer: String,
        @Part file: MultipartBody.Part
    ): ApiResponse<BusinessPhotoDto>

    @GET("pets/get-photo-url/{id}")
    suspend fun getPetPhotoUrl(
        @Header("Authorization") bearer: String,
        @Path("id") petId: String
    ): ApiResponse<SignedPetPhotoDto>

    @Multipart
    @POST("messages/send-photo")
    suspend fun sendChatPhoto(
        @Header("Authorization") bearer: String,
        @Query("conversationId") conversationId: String,
        @Part file: MultipartBody.Part
    ): ApiResponse<MessageDto>

    @GET("messages/get-photo-url")
    suspend fun getChatPhotoUrl(
        @Header("Authorization") bearer: String,
        @Query("conversationId") conversationId: String,
        @Query("messageId") messageId: String
    ): ApiResponse<MessagePhotoDto>
}
