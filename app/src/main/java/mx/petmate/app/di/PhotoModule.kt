package mx.petmate.app.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import mx.petmate.app.data.remote.PhotoApiService
import mx.petmate.app.data.repository.PhotoRepositoryImpl
import mx.petmate.app.domain.repository.PhotoRepository
import retrofit2.Retrofit

@Module
@InstallIn(SingletonComponent::class)
object PhotoModule {

    @Provides
    @Singleton
    fun providePhotoApiService(retrofit: Retrofit): PhotoApiService = retrofit.create(PhotoApiService::class.java)

    @Provides
    @Singleton
    fun providePhotoRepository(impl: PhotoRepositoryImpl): PhotoRepository = impl
}
