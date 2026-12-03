package mx.petmate.app.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import mx.petmate.app.BuildConfig
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AuthApiService
import mx.petmate.app.data.repository.RecoveryRepositoryImpl
import mx.petmate.app.domain.repository.RecoveryRepository

/**
 * Recuperacion de acceso (spec 002, T-004). Va aparte de `AuthModule` para que las pruebas que lo
 * reemplazan no pierdan este repositorio.
 */
@Module
@InstallIn(SingletonComponent::class)
object RecoveryModule {

    @Provides
    @Singleton
    fun provideRecoveryRepository(api: AuthApiService, dispatchers: DispatcherProvider): RecoveryRepository =
        if (BuildConfig.USE_FAKE_BACKEND) {
            // Sin backend real no hay a quien pedirle el enlace: responde igual que el real.
            object : RecoveryRepository {
                override suspend fun requestReset(email: String): AppResult<Unit> = AppResult.Success(Unit)

                override suspend fun resetPassword(token: String, newPassword: String): AppResult<Unit> =
                    AppResult.Success(Unit)
            }
        } else {
            RecoveryRepositoryImpl(api, dispatchers)
        }
}
