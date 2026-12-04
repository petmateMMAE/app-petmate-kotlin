package mx.petmate.app.di

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import mx.petmate.app.data.remote.AccountApiService
import mx.petmate.app.data.repository.AccountRepositoryImpl
import mx.petmate.app.domain.repository.AccountRepository
import retrofit2.Retrofit

/** Baja definitiva de la cuenta (spec 017, T-002). */
@Module
@InstallIn(SingletonComponent::class)
abstract class AccountModule {

    @Binds
    @Singleton
    abstract fun bindAccountRepository(impl: AccountRepositoryImpl): AccountRepository

    companion object {
        @Provides
        @Singleton
        fun provideAccountApiService(retrofit: Retrofit): AccountApiService =
            retrofit.create(AccountApiService::class.java)
    }
}
