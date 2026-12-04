package mx.petmate.app.data.session

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import mx.petmate.app.core.log.AndroidLogger
import mx.petmate.app.core.log.Logger
import mx.petmate.app.domain.model.User
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Los tokens de sesion se guardan cifrados (spec 001, T-014, C-10, riesgo G-08).
 *
 * La prueba que importa es la ultima: abre el archivo de preferencias en disco y busca el token dentro.
 * Un telefono con la pantalla rota que alguien lleva a reparar, o un respaldo mal hecho, exponen ese archivo;
 * si el token estuviera en texto claro, quien lo leyera entraria a la cuenta sin saber la contrasena.
 *
 * No basta con comprobar que `readAccessToken()` devuelve lo que se guardo: eso pasaria igual con
 * SharedPreferences normales. Hay que mirar los bytes.
 */
@RunWith(AndroidJUnit4::class)
class SessionStoreTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private lateinit var store: SessionStore

    private val usuario = User(id = "u-1", name = "Ana", email = "ana@example.com")
    private val acceso = "ACCESO-SECRETO-QUE-NO-DEBE-VERSE-EN-DISCO"
    private val refresco = "REFRESCO-SECRETO-QUE-NO-DEBE-VERSE-EN-DISCO"

    @Before
    fun setUp() {
        borrarArchivo()
        store = SessionStore(context, AndroidLogger())
    }

    @After
    fun tearDown() {
        store.clear()
        borrarArchivo()
    }

    private fun borrarArchivo() {
        File(context.filesDir.parentFile, "shared_prefs/$FILE_NAME.xml").delete()
    }

    @Test
    fun guarda_y_lee_los_tokens() {
        store.save(usuario, acceso, refresco)

        assertEquals(acceso, store.readAccessToken())
        assertEquals(refresco, store.readRefreshToken())
        assertEquals("ana@example.com", store.readUser()?.email)
    }

    @Test
    fun actualizar_los_tokens_reemplaza_los_anteriores() {
        store.save(usuario, acceso, refresco)

        store.updateTokens("ACCESO-NUEVO", "REFRESCO-NUEVO")

        // La rotacion del refresh token depende de esto: si quedara el viejo, la siguiente renovacion
        // presentaria un token ya consumido y el backend tumbaria la sesion por replay.
        assertEquals("ACCESO-NUEVO", store.readAccessToken())
        assertEquals("REFRESCO-NUEVO", store.readRefreshToken())
    }

    @Test
    fun clear_no_deja_rastro_de_la_sesion() {
        store.save(usuario, acceso, refresco)

        store.clear()

        // Cerrar sesion tiene que vaciar de verdad: si quedara el refresh token, la siguiente persona que
        // abra la app en ese telefono entraria a la cuenta anterior.
        assertNull(store.readAccessToken())
        assertNull(store.readRefreshToken())
        assertNull(store.readUser())
    }

    @Test
    fun leer_sin_sesion_devuelve_nulo_y_no_lanza() {
        // Es el estado del primer arranque. Una excepcion aqui seria un cierre al abrir la app.
        assertNull(store.readAccessToken())
        assertNull(store.readRefreshToken())
        assertNull(store.readUser())
    }

    @Test
    fun el_nombre_recordado_sobrevive_al_cierre_de_sesion() {
        store.save(usuario, acceso, refresco)
        store.rememberName("ana@example.com", "Ana")

        store.clear()

        // Deliberado: el nombre no es un secreto y sirve para saludar a quien vuelve. Lo que no puede
        // sobrevivir son los tokens, que la prueba de arriba ya comprueba.
        assertEquals("Ana", store.knownNameFor("ana@example.com"))
    }

    // ---- G-08: si el cifrado falla, se registra y se fuerza reautenticacion en lugar de caer ----

    @Test
    fun si_el_cifrado_falla_se_registra_y_no_se_cae() {
        // Un keyset corrupto NO sirve para reproducirlo: Tink lo detecta y genera uno nuevo en silencio (la
        // sesion se pierde, pero nada falla). Para forzar el fallo de verdad se usa un Context cuyo
        // almacenamiento lanza, que es lo que pasa cuando el Keystore o el disco no responden.
        val hostil = object : ContextWrapper(context) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences =
                throw IllegalStateException("Almacenamiento no disponible (prueba)")
        }
        val errores = mutableListOf<String>()
        val roto = SessionStore(
            hostil,
            object : Logger {
                override fun debug(tag: String, message: String) = Unit
                override fun error(tag: String, message: String, throwable: Throwable?) {
                    errores += message
                }
            }
        )

        // Leer no lanza: devuelve nulo, y nulo significa "no hay sesion", que manda a la pantalla de login.
        // Es la reautenticacion forzada: peor seria cerrar la app al abrirla.
        assertNull(roto.readAccessToken())
        assertNull(roto.readRefreshToken())
        assertNull(roto.readUser())
        // Y guardar tampoco lanza: la persona puede volver a iniciar sesion aunque el almacen este roto.
        roto.save(usuario, acceso, refresco)

        assertTrue("El fallo del cifrado debe quedar registrado.", errores.isNotEmpty())
    }

    // ---- C-10: la comprobacion que de verdad importa ----

    @Test
    fun los_tokens_no_aparecen_en_texto_claro_en_el_disco() {
        store.save(usuario, acceso, refresco)

        val archivo = File(context.filesDir.parentFile, "shared_prefs/$FILE_NAME.xml")
        // `apply()` escribe en segundo plano: en un telefono real el archivo tarda en aparecer.
        val limite = System.currentTimeMillis() + 5_000
        while (!archivo.exists() && System.currentTimeMillis() < limite) Thread.sleep(50)
        assertTrue("No se encontro el archivo de preferencias en ${archivo.absolutePath}", archivo.exists())

        val contenido = archivo.readText()

        assertFalse("El access token esta en texto claro en el disco.", contenido.contains(acceso))
        assertFalse("El refresh token esta en texto claro en el disco.", contenido.contains(refresco))
        // Tampoco las claves: EncryptedSharedPreferences cifra el nombre ademas del valor, asi que ni
        // siquiera se debe poder saber QUE hay guardado.
        assertFalse("El nombre de la clave esta en claro.", contenido.contains("accessToken"))
        assertFalse("El correo esta en texto claro en el disco.", contenido.contains("ana@example.com"))
    }

    @Test
    fun el_archivo_tiene_contenido_cifrado_y_no_esta_vacio() {
        // Si el cifrado fallara y el almacen quedara inerte, la prueba de arriba pasaria por la razon
        // equivocada: no habria texto claro porque no habria nada. Esta lo descarta.
        store.save(usuario, acceso, refresco)

        val archivo = File(context.filesDir.parentFile, "shared_prefs/$FILE_NAME.xml")
        // SharedPreferences escribe a disco en segundo plano: se espera a que el archivo aparezca.
        val limite = System.currentTimeMillis() + 3_000
        while (archivo.length() <= 100 && System.currentTimeMillis() < limite) Thread.sleep(50)
        assertTrue("El archivo deberia tener datos cifrados dentro.", archivo.length() > 100)
        assertEquals("Y lo guardado debe poder recuperarse.", acceso, store.readAccessToken())
    }

    private companion object {
        /** Mismo valor que `SessionStore.FILE_NAME`, que es privado. Abrir su visibilidad solo para
         * esta prueba seria relajar produccion por conveniencia del test. */
        const val FILE_NAME = "petmate_session"
    }
}
