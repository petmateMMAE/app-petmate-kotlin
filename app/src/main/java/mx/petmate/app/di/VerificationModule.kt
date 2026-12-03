package mx.petmate.app.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import mx.petmate.app.BuildConfig
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.VerificationApiService
import mx.petmate.app.data.repository.VerificationRepositoryImpl
import mx.petmate.app.domain.repository.VerificationRepository
import retrofit2.Retrofit

/** Verificacion de correo (spec 002, T-003). */
@Module
@InstallIn(SingletonComponent::class)
object VerificationModule {

    private const val FAKE_CODE = "123456"
    private const val HTTP_BAD_REQUEST = 400

    @Provides
    @Singleton
    fun provideVerificationApiService(retrofit: Retrofit): VerificationApiService =
        retrofit.create(VerificationApiService::class.java)

    @Provides
    @Singleton
    fun provideVerificationRepository(
        api: VerificationApiService,
        caller: AuthorizedCaller,
        dispatchers: DispatcherProvider
    ): VerificationRepository = if (BuildConfig.USE_FAKE_BACKEND) {
        // Sin backend real no hay correo: solo el codigo de prueba sirve y cualquier otro es incorrecto.
        object : VerificationRepository {
            override suspend fun resend(): AppResult<Unit> = AppResult.Success(Unit)

            override suspend fun verify(code: String): AppResult<Unit> =
                if (code == FAKE_CODE) AppResult.Success(Unit) else AppResult.Failure(AppError.Server(HTTP_BAD_REQUEST))
        }
    } else {
        VerificationRepositoryImpl(api, caller, dispatchers)
    }
}
