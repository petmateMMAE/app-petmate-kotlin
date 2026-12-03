package mx.petmate.app.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.data.repository.FakeAuthRepository
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.repository.AuthRepository
import javax.inject.Singleton

/** Las pruebas de navegacion usan el repositorio de sesion de ejemplo, no el servidor. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [AuthModule::class])
object TestAuthModule {
    @Provides
    @Singleton
    fun provideAuthRepository(sessionStore: SessionStore, dispatchers: DispatcherProvider): AuthRepository =
        FakeAuthRepository(sessionStore, dispatchers).let { fake ->
            // Los tokens de prueba no existen en el servidor real: un 401 no debe cerrar la sesion de la prueba.
            object : AuthRepository by fake {
                override fun expireSession() = Unit
            }
        }
}
