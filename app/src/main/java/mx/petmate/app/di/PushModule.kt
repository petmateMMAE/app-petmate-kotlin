package mx.petmate.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.log.Logger
import mx.petmate.app.data.account.DeviceDataWiper
import mx.petmate.app.data.local.PetMateDatabase
import mx.petmate.app.data.push.FirebasePushTokenProvider
import mx.petmate.app.data.push.NotificationActivation
import mx.petmate.app.data.push.NotificationPreferencesStore
import mx.petmate.app.data.push.PushMessageRouter
import mx.petmate.app.data.push.PushRegistrar
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.DeviceApiService
import mx.petmate.app.data.repository.PENDING_PHOTOS_DIR
import mx.petmate.app.data.session.SessionStore
import mx.petmate.app.domain.permissions.PermissionGateway
import mx.petmate.app.domain.push.DeviceRegistration
import mx.petmate.app.domain.push.PushTokenProvider
import mx.petmate.app.domain.usecase.LocalDataWiper
import mx.petmate.app.domain.usecase.WipeLocalDataUseCase

/**
 * Preferencias de notificacion en el telefono (spec 006, T-007 y T-009; aun sin Firebase: Q-01 a Q-03) y la
 * limpieza local de todo lo guardado (spec 017, T-009).
 */
@Module
@InstallIn(SingletonComponent::class)
object PushModule {

    @Provides
    @Singleton
    fun provideNotificationPreferencesStore(@ApplicationContext context: Context): NotificationPreferencesStore {
        val dataStore: DataStore<Preferences> = PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile("notification_preferences") },
        )
        return NotificationPreferencesStore(dataStore)
    }

    @Provides
    @Singleton
    fun provideLocalDataWiper(
        database: PetMateDatabase,
        store: NotificationPreferencesStore,
        sessionStore: SessionStore,
        dispatchers: DispatcherProvider,
        @ApplicationContext context: Context,
    ): LocalDataWiper = DeviceDataWiper(database, store, sessionStore, dispatchers) {
        File(context.filesDir, PENDING_PHOTOS_DIR).deleteRecursively()
    }

    @Provides
    fun provideWipeLocalDataUseCase(wiper: LocalDataWiper): WipeLocalDataUseCase = WipeLocalDataUseCase(wiper)

    /**
     * De donde sale el token de push: Firebase (proyecto petmate-616f4). Sin `google-services.json` en la
     * compilacion devuelve `null` y la app funciona igual sin push (D-19).
     */
    @Provides
    @Singleton
    fun providePushTokenProvider(@ApplicationContext context: Context): PushTokenProvider =
        FirebasePushTokenProvider(context)

    @Provides
    @Singleton
    fun providePushRegistrar(
        tokenProvider: PushTokenProvider,
        deviceApi: DeviceApiService,
        caller: AuthorizedCaller,
        dispatchers: DispatcherProvider,
        logger: Logger,
    ): PushRegistrar = PushRegistrar(tokenProvider, deviceApi, caller, dispatchers, logger)

    /** Lo que ven `LoginUseCase` y `LogoutUseCase`; `domain` no puede importar `data` (regla 3). */
    @Provides
    @Singleton
    fun provideDeviceRegistration(registrar: PushRegistrar): DeviceRegistration = registrar

    @Provides
    @Singleton
    fun providePushMessageRouter(
        store: NotificationPreferencesStore,
        logger: Logger,
    ): PushMessageRouter = PushMessageRouter(store, logger)

    @Provides
    @Singleton
    fun provideNotificationActivation(
        store: NotificationPreferencesStore,
        permissions: PermissionGateway,
    ): NotificationActivation = NotificationActivation(store, permissions)
}
