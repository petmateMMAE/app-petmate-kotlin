package mx.petmate.app.ui.pets

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import mx.petmate.app.domain.model.Pet
import mx.petmate.app.domain.model.PetSex
import mx.petmate.app.domain.model.PetSpecies
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Foto de la mascota en la tarjeta (spec 007, T-005).
 *
 * `coil-compose` quedo autorizado el 27/11/2026 y `Pet.photoUrl` ya llega al dominio, asi que
 * `PetAvatar` tiene que elegir entre la foto remota y la imagen local segun ese campo.
 *
 * Estas pruebas **no tocan la red**: comprueban cual de las dos ramas se dibuja, por su etiqueta.
 * Que la descarga funcione es cosa de Coil, no de esta pantalla; lo que aqui se puede romper es la
 * decision, y es lo que se prueba.
 */
@RunWith(AndroidJUnit4::class)
class PetAvatarTest {

    @get:Rule
    val compose = createComposeRule()

    private fun pet(photoUrl: String?) = Pet(
        id = "p1",
        name = "Luna",
        species = PetSpecies.Dog,
        breed = "Criollo",
        birthDate = "2023-01-15",
        sex = PetSex.Female,
        photoUrl = photoUrl,
    )

    private fun showAvatar(photoUrl: String?) {
        compose.setContent {
            PetMateEdelTheme {
                PetAvatar(name = "Luna", species = PetSpecies.Dog, size = 76.dp, petId = "p1", photoUrl = photoUrl)
            }
        }
    }

    @Test
    fun con_photoUrl_se_pinta_la_foto_remota() {
        showAvatar("https://petmate.mx/fotos/luna.jpg")

        compose.onNodeWithTag(PetAvatarTags.REMOTE).assertIsDisplayed()
        compose.onNodeWithTag(PetAvatarTags.LOCAL).assertDoesNotExist()
    }

    @Test
    fun sin_photoUrl_se_pinta_la_imagen_local() {
        showAvatar(null)

        compose.onNodeWithTag(PetAvatarTags.LOCAL).assertIsDisplayed()
        compose.onNodeWithTag(PetAvatarTags.REMOTE).assertDoesNotExist()
    }

    @Test
    fun una_photoUrl_en_blanco_se_trata_como_si_no_hubiera_foto() {
        // El backend manda photoUrl opcional; una cadena vacia no es una URL y no debe
        // dejar la tarjeta sin imagen.
        showAvatar("   ")

        compose.onNodeWithTag(PetAvatarTags.LOCAL).assertIsDisplayed()
        compose.onNodeWithTag(PetAvatarTags.REMOTE).assertDoesNotExist()
    }

    @Test
    fun la_tarjeta_de_la_lista_pasa_la_foto_de_esa_mascota() {
        // Que PetAvatar sepa decidir no sirve si la tarjeta no le entrega el campo.
        // Se dibuja la lista completa, que es la ruta real, no el avatar suelto.
        compose.setContent {
            PetMateEdelTheme {
                PetsContent(
                    state = PetsUiState(
                        isLoading = false,
                        pets = listOf(PetSummary(pet("https://petmate.mx/fotos/luna.jpg"), null, activeAllergies = 0)),
                    ),
                    userName = "Eduardo Olvera",
                    isGuest = false,
                    onTabSelected = {},
                    onPetClick = {},
                    onAddPet = {},
                    onNeedAccount = {},
                    onRetry = {},
                )
            }
        }

        compose.onNodeWithTag(PetAvatarTags.REMOTE, useUnmergedTree = true).assertIsDisplayed()
    }
}
