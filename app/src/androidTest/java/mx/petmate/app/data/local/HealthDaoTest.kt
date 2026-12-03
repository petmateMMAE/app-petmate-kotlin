package mx.petmate.app.data.local

import android.content.Context
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Carnet de salud guardado para leerse sin conexion (spec 008, T-002, C-01).
 *
 * Lo que importa de este DAO es que el carnet de una mascota NUNCA se mezcle con el de otra ni con el de otra
 * cuenta (el telefono puede cambiar de usuario), y que reemplazar el carnet no deje filas viejas: una vacuna que
 * el servidor ya borro no puede seguir apareciendo en el telefono.
 *
 * LIMITE: no prueba la migracion de las tablas de salud desde una version anterior; para eso hacen falta los
 * esquemas exportados de esas versiones (la base tiene `exportSchema = false`).
 */
@RunWith(AndroidJUnit4::class)
class HealthDaoTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var database: PetMateDatabase
    private lateinit var dao: HealthDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, PetMateDatabase::class.java).build()
        dao = database.healthDao()
    }

    @After
    fun tearDown() = database.close()

    private fun vaccine(owner: String, pet: String, id: String, on: String = "2026-05-01") =
        VaccineEntity(owner, pet, id, "Rabia", on, null, null, null, false, null)

    private fun allergy(owner: String, pet: String, id: String, name: String, active: Boolean) =
        AllergyEntity(owner, pet, id, name, "Allergy", null, active, false, null)

    private fun carnet(vaccines: List<VaccineEntity> = emptyList(), allergies: List<AllergyEntity> = emptyList()) =
        CarnetRows(vaccines, emptyList(), emptyList(), allergies)

    @Test
    fun cada_mascota_y_cada_cuenta_ven_solo_lo_suyo() = runBlocking {
        dao.upsertVaccines(
            listOf(
                vaccine("u1", "p1", "v1"),
                vaccine("u1", "p2", "v2"),
                vaccine("u2", "p1", "v3")
            )
        )

        assertEquals(listOf("v1"), dao.vaccines("u1", "p1").map { it.id })
        assertEquals(listOf("v2"), dao.vaccines("u1", "p2").map { it.id })
        assertEquals(
            "Otra cuenta con el mismo petId no comparte filas.",
            listOf("v3"),
            dao.vaccines("u2", "p1").map {
                it.id
            }
        )
    }

    @Test
    fun las_vacunas_salen_de_la_mas_reciente_a_la_mas_antigua() = runBlocking {
        dao.upsertVaccines(
            listOf(
                vaccine("u1", "p1", "vieja", on = "2025-01-10"),
                vaccine("u1", "p1", "nueva", on = "2026-06-10"),
                vaccine("u1", "p1", "media", on = "2025-12-01")
            )
        )

        assertEquals(listOf("nueva", "media", "vieja"), dao.vaccines("u1", "p1").map { it.id })
    }

    @Test
    fun las_alergias_activas_van_primero_y_las_inactivas_no_se_pierden() = runBlocking {
        dao.upsertAllergies(
            listOf(
                allergy("u1", "p1", "a1", "Zanahoria", active = false),
                allergy("u1", "p1", "a2", "Pollo", active = true),
                allergy("u1", "p1", "a3", "Atun", active = true)
            )
        )

        val nombres = dao.allergies("u1", "p1").map { it.name }

        // Activas primero y por nombre; la inactiva sigue en el historial, solo al final.
        assertEquals(listOf("Atun", "Pollo", "Zanahoria"), nombres)
    }

    @Test
    fun reemplazar_el_carnet_quita_lo_que_el_servidor_ya_no_tiene() = runBlocking {
        dao.replaceCarnet(
            "u1",
            "p1",
            carnet(vaccines = listOf(vaccine("u1", "p1", "v1"), vaccine("u1", "p1", "v2"))),
            100L
        )

        dao.replaceCarnet("u1", "p1", carnet(vaccines = listOf(vaccine("u1", "p1", "v2"))), 200L)

        assertEquals(listOf("v2"), dao.vaccines("u1", "p1").map { it.id })
        assertEquals(200L, dao.syncedAt("u1", "p1"))
    }

    @Test
    fun reemplazar_el_carnet_de_una_mascota_no_toca_a_las_demas() = runBlocking {
        dao.replaceCarnet("u1", "p1", carnet(vaccines = listOf(vaccine("u1", "p1", "v1"))), 100L)
        dao.replaceCarnet("u1", "p2", carnet(vaccines = listOf(vaccine("u1", "p2", "v2"))), 100L)

        dao.replaceCarnet("u1", "p1", carnet(), 300L)

        assertEquals(emptyList<String>(), dao.vaccines("u1", "p1").map { it.id })
        assertEquals("El carnet de p2 no se toca.", listOf("v2"), dao.vaccines("u1", "p2").map { it.id })
        assertEquals(100L, dao.syncedAt("u1", "p2"))
    }

    @Test
    fun la_marca_de_sincronizacion_se_observa_y_sin_carnet_es_nula() = runBlocking {
        assertNull(dao.syncedAt("u1", "p1"))
        assertNull(dao.observeSync("u1", "p1").first())

        dao.touch("u1", "p1", 500L)

        assertEquals(500L, dao.observeSync("u1", "p1").first())
    }

    @Test
    fun borrar_una_vacuna_solo_borra_esa_de_esa_cuenta() = runBlocking {
        dao.upsertVaccines(listOf(vaccine("u1", "p1", "v1"), vaccine("u2", "p1", "v1")))

        dao.deleteVaccine("u1", "v1")

        assertEquals(emptyList<String>(), dao.vaccines("u1", "p1").map { it.id })
        assertEquals("La de la otra cuenta sigue.", listOf("v1"), dao.vaccines("u2", "p1").map { it.id })
    }
}
