package mx.petmate.app.data.sync

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import mx.petmate.app.data.local.HealthDao
import mx.petmate.app.data.local.PetDao

/** Lo local que el motor de la cola lee y reescribe. */
class SyncStores @Inject constructor(
    val outbox: SyncOutbox,
    val operations: SyncOperationDao,
    val tombstones: TombstoneStore,
    val petDao: PetDao,
    val healthDao: HealthDao
)

/** La cola y el aviso a `WorkManager` de que hay algo nuevo en ella. */
class SyncKicker @Inject constructor(val outbox: SyncOutbox, @ApplicationContext private val context: Context) {
    fun kick() = OutboxSyncWorker.kick(context)
}
