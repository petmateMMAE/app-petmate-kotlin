package mx.petmate.app.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * La migracion 5 -> 6 conserva los datos (spec 007, T-002, C-10).
 *
 * Esta es la prueba que importa de una migracion: no que "compile", sino que una persona que ya tenia mascotas guardadas
 * las siga teniendo despues de actualizar la app. Hay testers en la 0.1.1; si una migracion pierde o rompe filas, el carnet
 * de salud de su mascota se va con ella.
 *
 * COMO SE ARMA LA BASE VIEJA. No hay esquemas exportados (`exportSchema = false`), asi que no se puede usar
 * `MigrationTestHelper`. Y este emulador es de API 27, con una SQLite sin `ALTER TABLE ... DROP COLUMN`. Por eso se crea la
 * base con Room en la version actual, y despues se RECREA la tabla `pets` con la forma que tenia en la version 5 (sin
 * `photoUrl`), se inserta una mascota y se baja `user_version` a 5. Al abrirla de nuevo con Room, tiene que correr la
 * migracion y llegar a un esquema que Room valide.
 *
 * LIMITE: solo cubre 5 -> 6. Las migraciones 1->2 ... 4->5 no se pueden reconstruir sin los esquemas de esas versiones.
 * Conviene activar `exportSchema = true` ahora, para que la proxima migracion si pueda probarse con `MigrationTestHelper`.
 */
@RunWith(AndroidJUnit4::class)
class PetMateDatabaseMigrationTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        context.deleteDatabase(DB)
    }

    @After
    fun tearDown() {
        context.deleteDatabase(DB)
    }

    private fun abrirConRoom(): PetMateDatabase = Room.databaseBuilder(context, PetMateDatabase::class.java, DB)
        .addMigrations(
            PetMateDatabase.MIGRATION_1_2,
            PetMateDatabase.MIGRATION_2_3,
            PetMateDatabase.MIGRATION_3_4,
            PetMateDatabase.MIGRATION_4_5,
            PetMateDatabase.MIGRATION_5_6
        )
        .build()

    /** Deja una base con el esquema de la version 5: `pets` sin `photoUrl`, con una mascota dentro. */
    private fun fabricarBaseVersion5() {
        abrirConRoom().apply {
            openHelper.writableDatabase // fuerza la creacion de todas las tablas
            close()
        }
        val ruta = context.getDatabasePath(DB).path
        val db = SQLiteDatabase.openDatabase(ruta, null, SQLiteDatabase.OPEN_READWRITE)
        try {
            db.execSQL("DROP INDEX IF EXISTS `index_pets_ownerId_active`")
            db.execSQL("DROP TABLE `pets`")
            db.execSQL(
                "CREATE TABLE `pets` (`ownerId` TEXT NOT NULL, `id` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                    "`species` TEXT NOT NULL, `breed` TEXT, `birthDate` TEXT, `sex` TEXT NOT NULL, " +
                    "`active` INTEGER NOT NULL, `syncedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`ownerId`, `id`))"
            )
            db.execSQL("CREATE INDEX `index_pets_ownerId_active` ON `pets` (`ownerId`, `active`)")
            db.execSQL(
                "INSERT INTO `pets` (`ownerId`,`id`,`name`,`species`,`breed`,`birthDate`,`sex`,`active`," +
                    "`syncedAtMillis`) " +
                    "VALUES ('u1','p1','Firulais','Perro','Beagle','2022-05-10','Male',1,1234)"
            )
            db.execSQL(
                "INSERT INTO `pets` (`ownerId`,`id`,`name`,`species`,`breed`,`birthDate`,`sex`,`active`," +
                    "`syncedAtMillis`) " +
                    "VALUES ('u2','p9','Michi','Gato',NULL,NULL,'Female',1,99)"
            )
            db.execSQL(
                "INSERT INTO `vaccines` (`ownerId`,`petId`,`id`,`name`,`appliedOn`,`batch`,`appliedBy`,`nextDoseOn`," +
                    "`byBusiness`,`businessName`) " +
                    "VALUES ('u1','p1','v1','Rabia','2026-03-10',NULL,NULL,NULL,1,'Vet Sur')"
            )
            db.execSQL("PRAGMA user_version = 5")
        } finally {
            db.close()
        }
    }

    @Test
    fun la_base_de_la_version_5_realmente_no_tiene_photoUrl() {
        fabricarBaseVersion5()

        // Control de la propia prueba: si la columna ya existiera, la migracion no probaria nada.
        val db = SQLiteDatabase.openDatabase(context.getDatabasePath(DB).path, null, SQLiteDatabase.OPEN_READONLY)
        val columnas = mutableListOf<String>()
        db.rawQuery("PRAGMA table_info(`pets`)", null).use { while (it.moveToNext()) columnas += it.getString(1) }
        db.close()

        assertTrue("La base de prueba debia ser de la version 5, sin photoUrl: $columnas", "photoUrl" !in columnas)
    }

    @Test
    fun migrar_de_5_a_6_conserva_las_mascotas_y_agrega_photoUrl() {
        fabricarBaseVersion5()

        val room = abrirConRoom()
        // Abrir y leer fuerza a Room a migrar y a VALIDAR el esquema resultante contra el que espera.
        val db = room.openHelper.writableDatabase
        val filas = mutableMapOf<String, Triple<String, String?, String?>>()
        db.query("SELECT `id`,`name`,`breed`,`photoUrl` FROM `pets`").use {
            while (it.moveToNext()) filas[it.getString(0)] = Triple(it.getString(1), it.getString(2), it.getString(3))
        }
        val version = db.version
        room.close()

        assertEquals(6, version)
        assertEquals("Las dos mascotas deben sobrevivir a la migracion.", setOf("p1", "p9"), filas.keys)
        assertEquals("Firulais", filas.getValue("p1").first)
        assertEquals("Beagle", filas.getValue("p1").second)
        // La columna nueva queda nula: una mascota guardada antes no tenia foto remota que conservar.
        assertNull(filas.getValue("p1").third)
    }

    @Test
    fun tras_migrar_se_sigue_filtrando_por_cuenta() {
        fabricarBaseVersion5()

        val room = abrirConRoom()
        val deU1 = kotlinx.coroutines.runBlocking { room.petDao().getActive("u1") }
        room.close()

        // El aislamiento entre cuentas no puede romperse por una migracion: u1 ve lo suyo y nada de u2.
        assertEquals(listOf("p1"), deU1.map { it.id })
    }

    @Test
    fun migrar_de_5_a_6_conserva_el_carnet_de_salud_con_su_origen() {
        fabricarBaseVersion5()

        val room = abrirConRoom()
        val vacunas = kotlinx.coroutines.runBlocking { room.healthDao().vaccines("u1", "p1") }
        room.close()

        assertEquals(listOf("Rabia"), vacunas.map { it.name })
        assertEquals("El origen veterinario no debe perderse al migrar.", true, vacunas.single().byBusiness)
    }

    private companion object {
        const val DB = "migration-5-6-test.db"
    }
}
