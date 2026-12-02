package mx.petmate.app.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * Objetos de transporte de la baja de cuenta (spec 017, T-002).
 *
 * Contrato real del backend: `DELETE /api/v1/users/me/delete` con
 * `DeleteAccountRequest { password }` en openapi.json del repositorio
 * backend-petmate-sdd-aspnetcore.
 *
 * El esquema trae `additionalProperties: false` y hay una prueba de contrato en el
 * backend (AccountDeletionEndpointsTests) que manda un `userId` de sobra y espera 400:
 * aqui va la contrasena y nada mas.
 */
@Serializable
data class DeleteAccountRequestDto(
    val password: String,
)
