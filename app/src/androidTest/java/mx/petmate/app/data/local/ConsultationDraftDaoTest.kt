package mx.petmate.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import mx.petmate.app.data.local.dao.ConsultationDraftDao
import mx.petmate.app.data.local.entity.ConsultationDraftEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Borrador de consulta guardado en el telefono (spec 014, T-007, C-12).
 *
 * Lo que importa aqui es que el veterinario no pierda lo que ya escribio. Una consulta se interrumpe todo el
 * tiempo —entra otro cliente, suena el telefono, Android mata la app para liberar memoria— y volver a teclear
 * el diagnostico desde cero es la clase de friccion que hace que la gente deje de usar la herramienta.
 */
@RunWith(AndroidJUnit4::class)
class ConsultationDraftDaoTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var database: PetMateDatabase
    private lateinit var dao: ConsultationDraftDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, PetMateDatabase::class.java).build()
        dao = database.consultationDraftDao()
    }

    @After
    fun tearDown() = database.close()

    private fun draft(
        owner: String = "u1",
        pet: String = "p1",
        diagnosis: String = "Otitis leve",
        saved: Long = 1_000L,
    ) = ConsultationDraftEntity(
        ownerId = owner,
        petId = pet,
        reason = "Se rasca la oreja",
        diagnosis = diagnosis,
        weightKg = 12.4,
        medicationsJson = """[{"name":"Gotas","dose":"3 gotas"}]""",
        savedAtMillis = saved,
    )

    @Test
    fun guarda_y_devuelve_el_borrador() = runBlocking {
        dao.upsert(draft())

        val stored = dao.get("u1", "p1")

        assertNotNull(stored)
        assertEquals("Otitis leve", stored!!.diagnosis)
        assertEquals("Se rasca la oreja", stored.reason)
        assertEquals(12.4, stored.weightKg ?: 0.0, 0.0001)
    }

    @Test
    fun upsert_reemplaza_en_vez_de_duplicar() = runBlocking {
        dao.upsert(draft(diagnosis = "Primera impresion"))
        dao.upsert(draft(diagnosis = "Otitis confirmada"))

        // Clave primaria (ownerId, petId): seguir escribiendo actualiza el mismo borrador, no acumula copias.
        assertEquals("Otitis confirmada", dao.get("u1", "p1")!!.diagnosis)
        assertEquals(1, dao.getAll("u1").size)
    }

    @Test
    fun cada_mascota_tiene_su_propio_borrador() = runBlocking {
        dao.upsert(draft(pet = "p1", diagnosis = "Otitis"))
        dao.upsert(draft(pet = "p2", diagnosis = "Dermatitis"))

        // Atender dos mascotas seguidas no puede mezclar sus diagnosticos.
        assertEquals("Otitis", dao.get("u1", "p1")!!.diagnosis)
        assertEquals("Dermatitis", dao.get("u1", "p2")!!.diagnosis)
    }

    @Test
    fun una_cuenta_no_ve_el_borrador_de_otra() = runBlocking {
        dao.upsert(draft(owner = "u1"))

        // Dos veterinarios en el mismo telefono no comparten consultas a medias. Lo filtra SQLite, no el
        // repositorio: una consulta mal escrita no puede saltarse el aislamiento.
        assertNull(dao.get("u2", "p1"))
        assertTrue(dao.getAll("u2").isEmpty())
        assertNotNull(dao.get("u1", "p1"))
    }

    @Test
    fun observar_emite_el_borrador_guardado() = runBlocking {
        dao.upsert(draft(diagnosis = "Otitis"))

        assertEquals("Otitis", dao.observe("u1", "p1").first()?.diagnosis)
    }

    @Test
    fun borrar_quita_solo_el_de_esa_mascota() = runBlocking {
        dao.upsert(draft(pet = "p1"))
        dao.upsert(draft(pet = "p2"))

        dao.delete("u1", "p1")

        // Cerrar una consulta no puede llevarse la de la mascota de al lado, que puede estar a medias.
        assertNull(dao.get("u1", "p1"))
        assertNotNull(dao.get("u1", "p2"))
    }

    @Test
    fun deleteOthers_deja_solo_el_de_la_sesion_activa() = runBlocking {
        dao.upsert(draft(owner = "u1"))
        dao.upsert(draft(owner = "u2"))

        dao.deleteOthers("u1")

        assertNotNull(dao.get("u1", "p1"))
        assertNull("Al cambiar de cuenta no queda rastro de la anterior.", dao.get("u2", "p1"))
    }

    // ---- C-12: el borrador sobrevive al cierre de la app ----

    @Test
    fun el_borrador_sobrevive_a_reabrir_la_base() = runBlocking {
        // Lo unico que no se puede probar en memoria. Es lo que ve la app cuando el sistema la mata por
        // falta de memoria y el veterinario la vuelve a abrir: su diagnostico a medias tiene que seguir ahi.
        context.deleteDatabase(DISK_DB)
        try {
            val before = Room.databaseBuilder(context, PetMateDatabase::class.java, DISK_DB).build()
            before.consultationDraftDao().upsert(draft(diagnosis = "Otitis externa, oido izquierdo"))
            before.close()

            val after = Room.databaseBuilder(context, PetMateDatabase::class.java, DISK_DB).build()
            val stored = after.consultationDraftDao().get("u1", "p1")
            after.close()

            assertEquals("Otitis externa, oido izquierdo", stored?.diagnosis)
            assertEquals("Se rasca la oreja", stored?.reason)
            assertEquals(12.4, stored?.weightKg ?: 0.0, 0.0001)
        } finally {
            context.deleteDatabase(DISK_DB)
        }
    }

    private companion object {
        const val DISK_DB = "consultation-draft-dao-test.db"
    }
}
