package mx.petmate.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mx.petmate.app.data.local.dao.MessageDao
import mx.petmate.app.data.local.entity.MessageEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Historial del chat guardado en el telefono (spec 016, T-004, D-05, C-14).
 *
 * Con doscientos mensajes sembrados en una base en memoria: el orden es el del servidor (`seq`), los
 * pendientes quedan abajo, el indice existe en el esquema real y la imagen **no** se guarda.
 */
@RunWith(AndroidJUnit4::class)
class MessageDaoTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var database: PetMateDatabase
    private lateinit var dao: MessageDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, PetMateDatabase::class.java).build()
        dao = database.messageDao()
    }

    @After
    fun tearDown() = database.close()

    private fun message(
        seq: Long,
        owner: String = "u1",
        conversation: String = "c1",
        status: String = "Sent",
        local: String? = null
    ) = MessageEntity(
        ownerId = owner,
        id = if (seq == MessageEntity.PENDING_SEQ) "local-$local" else "m$seq",
        conversationId = conversation,
        seq = seq,
        kind = "Text",
        isMine = seq % 2 == 0L,
        text = "mensaje $seq",
        createdAt = "2026-12-03T10:%02d:00Z".format((seq % 60).toInt()),
        hasPhoto = false,
        status = status,
        localId = local
    )

    @Test
    fun doscientos_mensajes_salen_en_el_orden_del_servidor() = runBlocking {
        // Se siembran al reves para que el orden no sea el de insercion.
        dao.upsert((200L downTo 1L).map { message(it) })

        val leidos = dao.observeConversation("u1", "c1").first()

        assertEquals(200, leidos.size)
        assertEquals((1L..200L).toList(), leidos.map { it.seq })
    }

    @Test
    fun un_pendiente_va_al_final_y_no_arriba_como_si_fuera_el_mas_viejo() = runBlocking {
        dao.upsert((1L..5L).map { message(it) } + message(MessageEntity.PENDING_SEQ, status = "Pending", local = "k1"))

        val leidos = dao.observeConversation("u1", "c1").first()

        assertEquals("Pending", leidos.last().status)
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 0L), leidos.map { it.seq })
    }

    @Test
    fun el_cursor_es_el_ultimo_confirmado_y_no_un_pendiente() = runBlocking {
        dao.upsert((1L..10L).map { message(it) } + message(MessageEntity.PENDING_SEQ, status = "Pending", local = "k1"))

        assertEquals("m10", dao.lastConfirmed("u1", "c1")?.id)
    }

    @Test
    fun dos_cuentas_en_el_mismo_telefono_no_se_ven_los_mensajes() = runBlocking {
        dao.upsert(listOf(message(1, owner = "u1"), message(1, owner = "u2")))

        assertEquals(1, dao.getConversation("u1", "c1").size)

        dao.deleteOthers("u1")

        assertTrue(dao.getConversation("u2", "c1").isEmpty())
        assertEquals(1, dao.getConversation("u1", "c1").size)
    }

    @Test
    fun el_esquema_real_tiene_el_indice_por_conversacion_y_no_guarda_la_imagen() {
        val indices = database.query("PRAGMA index_list(messages)", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name"))) }
        }
        val columnas = database.query("PRAGMA table_info(messages)", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(c.getColumnIndexOrThrow("name")).lowercase()) }
        }

        assertTrue("falta el indice (ownerId, conversationId, seq): $indices", indices.any { "conversationId" in it })
        assertTrue("hasphoto" in columnas)
        // D-05: se guarda la referencia (hasPhoto), jamas la URL firmada ni los bytes.
        assertFalse(columnas.any { "url" in it || "blob" in it || "image" in it || "bytes" in it })
    }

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
