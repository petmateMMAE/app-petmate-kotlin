package mx.petmate.app.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import mx.petmate.app.data.moderation.RemoteModerationGateway
import mx.petmate.app.data.remote.ModerationApiService
import mx.petmate.app.domain.moderation.ModerationGateway
import retrofit2.Retrofit

/**
 * Punto unico de moderacion (spec 001, T-037; constitucion P13). Texto va al backend (`moderation/check-text`,
 * spec 004 T-002); imagen y video siguen como "no validado" hasta que el backend los modere.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ModerationModule {

    @Binds
    @Singleton
    abstract fun bindModerationGateway(impl: RemoteModerationGateway): ModerationGateway

    companion object {
        @Provides
        @Singleton
        fun provideModerationApiService(retrofit: Retrofit): ModerationApiService =
            retrofit.create(ModerationApiService::class.java)
    }
}
