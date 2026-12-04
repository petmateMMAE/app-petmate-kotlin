package mx.petmate.app.ui.navigation

import kotlinx.serialization.Serializable

/**
 * Destinos de navegacion con tipo (Navigation Compose 2.8). Cada destino es una clase: un argumento mal escrito o
 * faltante ya no compila. El nombre de cada propiedad es la llave que lee el `SavedStateHandle` de los ViewModels.
 */
object Route {
    /** Llave del id de mascota en el `SavedStateHandle` (es el nombre de la propiedad `petId`). */
    const val ARG_PET_ID = "petId"

    // Arranque (mientras se revisa la sesion) y los tres grafos anidados del NavHost unico.
    @Serializable data object Boot

    @Serializable data object AuthGraph

    @Serializable data object MainGraph

    @Serializable data object BizGraph

    // Identidad
    @Serializable data object Splash

    @Serializable data object Welcome

    @Serializable data object Login

    @Serializable data object Register

    @Serializable data object Recovery

    @Serializable data object ResetPassword

    // Contenido
    @Serializable data object Map

    @Serializable data object Home

    @Serializable data object Legal

    @Serializable data object DeleteAccount

    @Serializable data object EmailCode

    @Serializable data object Settings

    @Serializable data object Reminders

    @Serializable data object Affiliate

    // Mascotas y carnet (specs 007, 008 y 009)
    @Serializable data object Pets

    @Serializable data class PetForm(val petId: String? = null)

    @Serializable data class Carnet(val petId: String)

    @Serializable data class Qr(val petId: String)

    @Serializable data class Vaccines(val petId: String)

    @Serializable data class VaccineForm(val petId: String)

    @Serializable data class Deworm(val petId: String)

    @Serializable data class DewormForm(val petId: String)

    @Serializable data class Weight(val petId: String)

    @Serializable data class Allergies(val petId: String)

    @Serializable data class AllergyForm(val petId: String, val allergyId: String? = null)

    @Serializable data class History(val petId: String)

    @Serializable data class Assistant(val petId: String)

    @Serializable data class Share(val petId: String)

    @Serializable data class Consultation(val consultationId: String)

    @Serializable data class FollowUp(val consultationId: String)

    @Serializable data class Chat(val conversationId: String, val petName: String? = null)

    @Serializable data object Chats

    // Negocios (specs 010 a 013)
    @Serializable data class BizProfile(val businessId: String)

    @Serializable data object BizPanel

    @Serializable data object BizScanner

    @Serializable data object BizAttended

    @Serializable data object BizProfileTab

    @Serializable data object BizEdit

    @Serializable data object BizLocation

    @Serializable data object BizServices

    @Serializable data class BizServiceForm(val serviceId: String? = null)
}
