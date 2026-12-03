package mx.petmate.app.di

import android.content.Context
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull
import mx.petmate.app.BuildConfig
import mx.petmate.app.core.coroutines.DispatcherProvider
import mx.petmate.app.core.log.Logger
import mx.petmate.app.data.local.HealthDao
import mx.petmate.app.data.local.PetDao
import mx.petmate.app.data.local.dao.MessageDao
import mx.petmate.app.data.remote.AuthorizedCaller
import mx.petmate.app.data.remote.ChatApiService
import mx.petmate.app.data.remote.PetsApiService
import mx.petmate.app.data.repository.OfflineFirstPetRepository
import mx.petmate.app.data.repository.PetRepositoryImpl
import mx.petmate.app.data.repository.PetRepositoryRouter
import mx.petmate.app.data.repository.SamplePetRepository
import mx.petmate.app.data.sync.AttachmentSender
import mx.petmate.app.data.sync.OutboxSyncRunner
import mx.petmate.app.data.sync.OutboxSyncWorker
import mx.petmate.app.data.sync.PetSyncSender
import mx.petmate.app.data.sync.SyncOutbox
import mx.petmate.app.data.sync.SyncScheduler
import mx.petmate.app.data.sync.SyncStores
import mx.petmate.app.data.sync.TombstoneStore
import mx.petmate.app.domain.model.SessionState
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.repository.AuthRepository
import mx.petmate.app.domain.repository.PetRepository
import mx.petmate.app.domain.repository.PhotoRepository
import retrofit2.Retrofit

/**
 * Mascotas, QR y carnet: Room con el backend detras (offline-first), o datos de ejemplo en el modo demo y con el
 * backend simulado.
 */
@Module
@InstallIn(SingletonComponent::class)
object PetsModule {

    @Provides
    @Singleton
    fun providePetsApiService(retrofit: Retrofit): PetsApiService = retrofit.create(PetsApiService::class.java)

    @Provides
    @Singleton
    fun providePetRepository(
        api: PetsApiService,
        caller: AuthorizedCaller,
        authRepository: AuthRepository,
        dispatchers: DispatcherProvider,
        petDao: PetDao,
        healthDao: HealthDao,
        syncOutbox: SyncOutbox,
        tombstoneStore: TombstoneStore,
        @ApplicationContext context: Context
    ): PetRepository {
        val sample = SamplePetRepository()
        if (BuildConfig.USE_FAKE_BACKEND) return sample
        val session = authRepository.sessionState.stateIn(
            scope = CoroutineScope(SupervisorJob() + dispatchers.default),
            started = SharingStarted.Eagerly,
            initialValue = SessionState.Checking
        )
        // Sesion real: Room es la fuente de verdad y el backend la actualiza (specs 007/T-004 y 008/T-005, P4).
        val offlineFirst = OfflineFirstPetRepository(
            remote = PetRepositoryImpl(api, caller, dispatchers),
            petDao = petDao,
            healthDao = healthDao,
            currentUserId = { (session.value as? SessionState.SignedIn)?.user?.id },
            dispatchers = dispatchers,
            outbox = syncOutbox,
            tombstones = tombstoneStore,
            onQueued = { OutboxSyncWorker.kick(context) }
        )
        return PetRepositoryRouter(
            remote = offlineFirst,
            demo = sample,
            isGuest = { session.value == SessionState.Guest }
        )
    }

    /** Lo que la cola envia y no es del carnet: mensajes del chat y fotos. */
    @Provides
    @Singleton
    fun provideAttachmentSender(
        chatApi: ChatApiService,
        caller: AuthorizedCaller,
        messageDao: MessageDao,
        photos: PhotoRepository,
        moderation: ModerationGateway,
        authRepository: AuthRepository
    ): AttachmentSender = AttachmentSender(chatApi, caller, messageDao, photos, moderation) {
        (authRepository.sessionState.first { it !is SessionState.Checking } as? SessionState.SignedIn)?.user?.id
    }

    /** El motor que vacia la cola de cambios sin conexion (spec 005). Lo usa `OutboxSyncWorker`. */
    @Provides
    @Singleton
    fun provideOutboxSyncRunner(
        api: PetsApiService,
        caller: AuthorizedCaller,
        authRepository: AuthRepository,
        dispatchers: DispatcherProvider,
        stores: SyncStores,
        logger: Logger,
        attachments: AttachmentSender
    ): OutboxSyncRunner = OutboxSyncRunner(
        outbox = stores.outbox,
        planner = SyncScheduler(),
        tombstones = stores.tombstones,
        sender = PetSyncSender(PetRepositoryImpl(api, caller, dispatchers)),
        operations = stores.operations,
        petDao = stores.petDao,
        healthDao = stores.healthDao,
        currentUserId = {
            val state = withTimeoutOrNull(SESSION_WAIT_MILLIS) {
                authRepository.sessionState.first { it !is SessionState.Checking }
            }
            (state as? SessionState.SignedIn)?.user?.id
        },
        logger = logger,
        attachments = attachments
    )

    private const val SESSION_WAIT_MILLIS = 5_000L
}
