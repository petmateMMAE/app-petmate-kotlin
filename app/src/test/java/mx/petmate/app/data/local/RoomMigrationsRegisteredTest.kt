package mx.petmate.app.data.local

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ninguna migracion de Room puede quedar sin registrar (spec 007, T-002; riesgo de actualizar una app publicada).
 *
 * El fallo que esto impide es el mas comun y el mas feo: se sube `version` de la base, se escribe la migracion y se
 * olvida agregarla a `addMigrations`. Compila, las pruebas de JVM pasan, y la app se CAE AL ABRIR en el telefono de
 * cada persona que actualiza, porque Room no encuentra el camino de la version vieja a la nueva. Como `Room` usa
 * `fallbackToDestructiveMigration` solo si se le pide —aqui no— lo que pasa es una excepcion al arrancar, no una base
 * vacia.
 *
 * Hay testers en la 0.1.1 con una base de una version anterior: cada migracion tiene que estar.
 *
 * Se lee el codigo real (la version declarada y la lista registrada), no una constante copiada en la prueba.
 */
class RoomMigrationsRegisteredTest {

    private val base = File("src/main/java/mx/petmate/app")
    private val database = File(base, "data/local/PetMateDatabase.kt").readText()
    private val module = File(base, "di/DatabaseModule.kt").readText()

    private val declaredVersion: Int = Regex("""version\s*=\s*(\d+)""").find(database)!!.groupValues[1].toInt()

    /** Migraciones definidas en la base: `MIGRATION_A_B = object : Migration(A, B)`. */
    private val defined: List<Pair<Int, Int>> =
        Regex("""val MIGRATION_(\d+)_(\d+)\s*=\s*object\s*:\s*Migration\(\s*(\d+)\s*,\s*(\d+)\s*\)""")
            .findAll(database)
            .map { Pair(it.groupValues[3].toInt(), it.groupValues[4].toInt()) }
            .toList()

    /** Migraciones que el modulo realmente le pasa a Room. */
    private val registered: Set<Pair<Int, Int>> =
        Regex("""PetMateDatabase\.MIGRATION_(\d+)_(\d+)""")
            .findAll(module.substringAfter("addMigrations"))
            .map { Pair(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }
            .toSet()

    @Test
    fun `hay una migracion por cada salto de version, sin huecos`() {
        val esperadas = (1 until declaredVersion).map { it to it + 1 }

        assertTrue("No se encontro ninguna migracion definida; la lectura del codigo fallo.", defined.isNotEmpty())
        assertEquals(
            "La base declara la version $declaredVersion: debe haber una migracion de cada version a la siguiente.",
            esperadas,
            defined.sortedBy { it.first },
        )
    }

    @Test
    fun `todas las migraciones definidas estan registradas en el modulo`() {
        val sinRegistrar = defined.filter { it !in registered }

        assertTrue(
            "Migraciones definidas pero NO registradas en DatabaseModule.addMigrations: $sinRegistrar. " +
                "La app se caeria al abrir en cada telefono que venga de esa version.",
            sinRegistrar.isEmpty(),
        )
    }

    @Test
    fun `cada migracion declara en su nombre los mismos numeros que en su constructor`() {
        // MIGRATION_4_5 = object : Migration(4, 5). Si el nombre y los numeros no coinciden, alguien copio y pego y
        // la migracion se aplica a un salto distinto del que dice su nombre.
        val nombres = Regex("""val MIGRATION_(\d+)_(\d+)""").findAll(database)
            .map { Pair(it.groupValues[1].toInt(), it.groupValues[2].toInt()) }.toList()

        assertEquals(nombres, defined)
    }

    @Test
    fun `no se usa la migracion destructiva`() {
        // Borrar la base al actualizar perderia el carnet de salud de cada mascota. Una migracion que no se sabe
        // escribir se arregla; no se apaga con fallbackToDestructiveMigration.
        assertTrue(!module.contains("fallbackToDestructiveMigration"))
    }
}
