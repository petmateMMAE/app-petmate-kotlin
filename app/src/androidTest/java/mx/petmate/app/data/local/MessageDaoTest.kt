package mx.petmate.app.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mx.petmate.app.data.local.entity.MessageEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Historial del chat paginado con doscientos mensajes (spec 016, T-004). */
@RunWith(AndroidJUnit4::class)
class MessageDaoTest {

    private lateinit var database: PetMateDatabase

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, PetMateDatabase::class.java).build()
    }

    @After
    fun tearDown() = database.close()

    private fun row(seq: Long) = MessageEntity(
        ownerId = "ana", id = "m$seq", conversationId = "c1", seq = seq, kind = "Text", isMine = false,
        text = "hola $seq", createdAt = "2026-12-03T10:00:00Z", hasPhoto = false, status = "Sent", localId = null
    )

    @Test
    fun entregaLaPaginaMasRecienteEnOrden() = runBlocking {
        val dao = database.messageDao()
        dao.upsert((1L..200L).map { row(it) })

        val page = dao.observeLatest("ana", "c1", 30).first()

        assertEquals(30, page.size)
        assertEquals("m171", page.first().id)
        assertEquals("m200", page.last().id)
    }
}
