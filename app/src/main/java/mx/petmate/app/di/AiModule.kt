package mx.petmate.app.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import mx.petmate.app.data.remote.AiApiService
import mx.petmate.app.data.remote.RetryInterceptor
import mx.petmate.app.data.repository.AiRepositoryImpl
import mx.petmate.app.domain.repository.AiRepository
import okhttp3.OkHttpClient
import retrofit2.Retrofit

private const val ANSWER_TIMEOUT_SECONDS = 60L

@Module
@InstallIn(SingletonComponent::class)
object AiModule {

    /** Sin reintentos automaticos (cada pregunta gasta cupo) y con mas espera: el modelo tarda. */
    @Provides
    @Singleton
    fun provideAiApiService(retrofit: Retrofit, client: OkHttpClient): AiApiService {
        val patient = client.newBuilder().readTimeout(ANSWER_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        patient.interceptors().removeAll { it is RetryInterceptor }
        return retrofit.newBuilder().client(patient.build()).build().create(AiApiService::class.java)
    }

    @Provides
    @Singleton
    fun provideAiRepository(impl: AiRepositoryImpl): AiRepository = impl
}
