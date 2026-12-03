package mx.petmate.app.data.repository

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.log.Logger
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.remote.dto.AuthDataDto
import mx.petmate.app.data.remote.dto.ForgotPasswordRequestDto
import mx.petmate.app.data.remote.dto.LoginRequestDto
import mx.petmate.app.data.remote.dto.LogoutRequestDto
import mx.petmate.app.data.remote.dto.ProfileDto
import mx.petmate.app.data.remote.dto.RefreshRequestDto
import mx.petmate.app.data.remote.dto.RegisterRequestDto
import mx.petmate.app.data.remote.dto.UpdateProfileRequestDto
import mx.petmate.app.data.remote.dto.UserDto
import mx.petmate.app.data.remote.toAppError
import mx.petmate.app.data.remote.toDomain
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.model.LoginCredentials
import mx.petmate.app.domain.model.RegisterData
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.model.User
import mx.petmate.app.domain.model.UserProfile
import mx.petmate.app.domain.repository.AuthRepository
import retrofit2.HttpException

/**
 * Implementacion contra el backend real (PetMate API en Azure).
 *
 * Se activa con USE_FAKE_BACKEND=false (valor por defecto desde el 06/11/2026).
 * Contrato: docs/api/endpoints.md del repositorio backend (spec 002, Q-01).
 */
@Singleton
class AuthRepositoryImpl @Inject constructor(
    private val api: AuthApiService,
    private val sessionStore: SessionStore,
    private val dispatchers: DispatcherProvider,
    private val logger: Logger
) : AuthRepository {

    private val state = MutableStateFlow<SessionState>(SessionState.Checking)

    override val sessionState: Flow<SessionState> = state.asStateFlow()

    override suspend fun restoreSession() = withContext(dispatchers.io) {
        val saved = sessionStore.readUser()
        state.value = if (saved != null) signedIn(saved) else SessionState.SignedOut
    }

    override suspend fun register(data: RegisterData): AppResult<User> = withContext(dispatchers.io) {
        val email = data.email.trim()
        val name = data.name.trim()
        runCatching {
            // pm-085: el nombre viaja en el mismo registro (obligatorio, 1 a 80 caracteres).
            requireData(
                api.register(RegisterRequestDto(displayName = name, email = email, password = data.password)).data
            )
        }.fold(
            onSuccess = { auth ->
                sessionStore.rememberName(email, name)
                signIn(auth, localName = auth.user.displayName ?: name)
            },
            onFailure = { AppResult.Failure(it.toAppError()) }
        )
    }

    override suspend fun login(credentials: LoginCredentials): AppResult<User> = withContext(dispatchers.io) {
        val email = credentials.email.trim()
        runCatching {
            requireData(api.login(LoginRequestDto(email = email, password = credentials.password)).data)
        }.fold(
            onSuccess = { auth ->
                // Desde pm-085 la sesion trae el nombre. Si no viene, se pide el perfil (mejor esfuerzo).
                val serverName = auth.user.displayName?.takeIf { it.isNotBlank() }
                    ?: runCatching { api.getProfile(bearer(auth.accessToken)).data?.displayName }.getOrNull()
                signIn(auth, localName = serverName ?: sessionStore.knownNameFor(email))
            },
            onFailure = { AppResult.Failure(it.toAppError()) }
        )
    }

    override suspend fun logout(): AppResult<Unit> = withContext(dispatchers.io) {
        // Lo local se borra primero: el usuario pidio salir y sale sin esperar al
        // servidor (spec 002, T-010 y C-11). Sin red la sesion remota vence sola (Q-06).
        val access = sessionStore.readAccessToken()
        val refresh = sessionStore.readRefreshToken()
        endSession()
        // NonCancellable: al cerrar sesion se desmonta la pantalla que llamo.
        val remote = runCatching { withContext(NonCancellable) { revokeRemoteSession(access, refresh) } }
        remote.exceptionOrNull()?.let {
            logger.error(TAG, "No se pudo invalidar la sesion en el servidor", it)
        }
        AppResult.Success(Unit)
    }

    override suspend fun requestPasswordReset(email: String): AppResult<Unit> = withContext(dispatchers.io) {
        runCatching { api.forgotPassword(ForgotPasswordRequestDto(email)) }.fold(
            onSuccess = { AppResult.Success(Unit) },
            onFailure = { AppResult.Failure(it.toAppError()) }
        )
    }

    override fun enterGuestMode() {
        if (state.value is SessionState.SignedIn) return
        state.value = SessionState.Guest
    }

    override fun exitGuestMode() {
        if (state.value == SessionState.Guest) state.value = SessionState.SignedOut
    }

    override fun expireSession() = endSession()

    override suspend fun refreshSession(): AppResult<User> = withContext(dispatchers.io) {
        val refresh = sessionStore.readRefreshToken()
        if (refresh.isNullOrBlank()) {
            endSession()
            return@withContext AppResult.Failure(AppError.Unauthorized)
        }
        runCatching { requireData(api.refresh(RefreshRequestDto(refresh)).data) }.fold(
            onSuccess = { auth -> signIn(auth, localName = auth.user.displayName ?: sessionStore.readUser()?.name) },
            onFailure = {
                val error = it.toAppError()
                if (error == AppError.Unauthorized) endSession()
                AppResult.Failure(error)
            }
        )
    }

    override fun setBusinessMode(enabled: Boolean) {
        sessionStore.saveMode(if (enabled) MODE_BUSINESS else MODE_OWNER)
        // Se vuelve a emitir el usuario para que la navegacion cambie de grafo.
        sessionStore.readUser()?.let { state.value = signedIn(it) }
    }

    override fun isBusinessMode(): Boolean =
        sessionStore.readUser()?.businessType != null && sessionStore.readMode() == MODE_BUSINESS

    override suspend fun loadProfile(): AppResult<UserProfile> = withContext(dispatchers.io) {
        authorized { access -> api.getProfile(bearer(access)).data }
    }

    override suspend fun updateName(name: String): AppResult<UserProfile> = withContext(dispatchers.io) {
        authorized { access -> api.updateProfile(bearer(access), UpdateProfileRequestDto(name.trim())).data }
    }

    /**
     * Ejecuta una llamada autenticada. Si el access token (15 min) expiro, lo renueva una vez con el
     * refresh token y reintenta. Si la renovacion tambien es rechazada, la sesion ya no sirve: se cierra.
     */
    private suspend fun authorized(call: suspend (String) -> ProfileDto?): AppResult<UserProfile> {
        val access = sessionStore.readAccessToken()
        val refresh = sessionStore.readRefreshToken()
        if (access.isNullOrBlank() || refresh.isNullOrBlank()) {
            endSession()
            return AppResult.Failure(AppError.Unauthorized)
        }
        return runCatching {
            try {
                requireProfile(call(access))
            } catch (e: HttpException) {
                if (e.code() != 401) throw e
                val renewed = requireData(api.refresh(RefreshRequestDto(refresh)).data)
                sessionStore.updateTokens(renewed.accessToken, renewed.refreshToken)
                requireProfile(call(renewed.accessToken))
            }
        }.fold(
            onSuccess = { dto -> AppResult.Success(rememberProfile(dto)) },
            onFailure = {
                val error = it.toAppError()
                if (error == AppError.Unauthorized) endSession()
                AppResult.Failure(error)
            }
        )
    }

    /** Guarda el nombre del servidor como el vigente y actualiza el usuario de la sesion. */
    private fun rememberProfile(dto: ProfileDto): UserProfile {
        val name = dto.displayName?.takeIf { it.isNotBlank() }
            ?: sessionStore.knownNameFor(dto.email)
            ?: dto.email.substringBefore('@')
        sessionStore.rememberName(dto.email, name)
        val current = sessionStore.readUser()
        if (current != null && current.name != name) {
            val updated = current.copy(name = name)
            sessionStore.saveUser(updated)
            state.value = signedIn(updated)
        }
        return UserProfile(
            id = dto.id,
            email = dto.email,
            name = name,
            isAffiliate = dto.role == UserDto.ROLE_BUSINESS,
            memberSince = dto.createdAt
        )
    }

    /**
     * Revoca la sesion en el servidor. Si el access token ya expiro, lo renueva con el refresh token
     * y reintenta una sola vez, como indica el contrato de logout.
     */
    private suspend fun revokeRemoteSession(access: String?, refresh: String?) {
        if (access.isNullOrBlank() || refresh.isNullOrBlank()) return
        try {
            api.logout(bearer(access), LogoutRequestDto(refresh))
        } catch (e: HttpException) {
            if (e.code() != 401) throw e
            val renewed = requireData(api.refresh(RefreshRequestDto(refresh)).data)
            // Los tokens renovados solo sirven para revocar: no se guardan.
            api.logout(bearer(renewed.accessToken), LogoutRequestDto(renewed.refreshToken))
        }
    }

    private fun signIn(data: AuthDataDto, localName: String?): AppResult<User> {
        val user = data.user.toDomain(localName)
        sessionStore.save(user, data.accessToken, data.refreshToken)
        state.value = signedIn(user)
        return AppResult.Success(user)
    }

    private fun endSession() {
        sessionStore.clear()
        state.value = SessionState.SignedOut
    }

    private fun requireData(data: AuthDataDto?): AuthDataDto =
        data ?: throw IllegalStateException("Respuesta de autenticacion sin data")

    private fun requireProfile(data: ProfileDto?): ProfileDto =
        data ?: throw IllegalStateException("Respuesta de perfil sin data")

    private fun bearer(token: String) = "Bearer $token"

    private fun signedIn(user: User) = SessionState.SignedIn(
        user,
        businessMode = user.businessType != null && sessionStore.readMode() == MODE_BUSINESS
    )

    private companion object {
        const val TAG = "AuthRepository"
        const val MODE_BUSINESS = "business"
        const val MODE_OWNER = "owner"
    }
}
