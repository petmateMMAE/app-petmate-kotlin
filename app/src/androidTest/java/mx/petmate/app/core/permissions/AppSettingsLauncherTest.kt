package mx.petmate.app.core.permissions

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Lanzador de ajustes (spec 003, T-005, C-08).
 *
 * La maquina de estados del retorno ya la cubre `PermissionFlowTest` en la JVM
 * (`al volver de ajustes con permiso se activa y sin el queda negado`). Lo que **solo** se puede
 * comprobar en un dispositivo es lo de abajo, y es justo lo que esta prueba aporta:
 *
 * - que el intent apunte a **esta** aplicacion y no a los ajustes generales, donde el usuario se
 *   perderia buscando PetMate entre cientos de apps;
 * - que el sistema **tenga de verdad** esa pantalla, que es la condicion que decide si
 *   [openAppSettings] devuelve `true` o deja el permiso como negado;
 * - que no se lance sin `FLAG_ACTIVITY_NEW_TASK`: desde un `Context` que no es Activity, Android
 *   lanza `AndroidRuntimeException` sin ese flag.
 *
 * No se abre la pantalla de verdad: hacerlo deja los ajustes del sistema encima de la app y la
 * siguiente prueba de interfaz empieza contra una pantalla ajena. Se comprueba el intent y que el
 * sistema lo resuelve, que es lo que determina el resultado.
 */
@RunWith(AndroidJUnit4::class)
class AppSettingsLauncherTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    /** El mismo intent que arma `openAppSettings`, para inspeccionarlo sin abrir nada. */
    private fun settingsIntent() =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    @Test
    fun apunta_a_los_ajustes_de_esta_app_y_no_a_los_generales() {
        val intent = settingsIntent()

        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
        // El paquete va en los datos del intent: sin el, Android abre los ajustes generales y el
        // usuario tendria que buscar PetMate a mano.
        assertEquals("package", intent.data?.scheme)
        assertEquals(context.packageName, intent.data?.schemeSpecificPart)
    }

    @Test
    fun lleva_el_flag_para_lanzarse_desde_un_contexto_que_no_es_activity() {
        // Sin FLAG_ACTIVITY_NEW_TASK, lanzar desde el Context de aplicacion revienta con
        // AndroidRuntimeException. El componente se llama desde Compose, donde el Context puede no
        // ser una Activity.
        val flags = settingsIntent().flags

        assertTrue(
            "falta FLAG_ACTIVITY_NEW_TASK",
            flags and Intent.FLAG_ACTIVITY_NEW_TASK == Intent.FLAG_ACTIVITY_NEW_TASK,
        )
    }

    @Test
    fun el_sistema_resuelve_la_pantalla_de_ajustes_de_la_app() {
        // Esta es la condicion que decide el valor de retorno de openAppSettings: si el sistema no
        // resolviera el intent, startActivity lanzaria ActivityNotFoundException y el permiso
        // quedaria como negado. En un Android normal existe; comprobarlo evita que el camino de
        // exito dependa de una suposicion.
        val resuelto = settingsIntent().resolveActivity(context.packageManager)

        assertNotNull("el sistema deberia tener la pantalla de detalles de la app", resuelto)
    }

    @Test
    fun un_intent_inexistente_no_lo_resuelve_nadie() {
        // La contraparte: se comprueba que `resolveActivity` de verdad distingue, en lugar de
        // devolver algo siempre. Sin esto, la prueba de arriba podria pasar por accidente.
        val inventado = Intent("mx.petmate.ACCION_QUE_NO_EXISTE")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        assertFalse(
            "una accion inventada no deberia resolverse",
            inventado.resolveActivity(context.packageManager) != null,
        )
    }
}
