package mx.petmate.app.core.permissions

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ningun permiso se pide al arrancar la app (spec 001, T-034, decision D-16).
 *
 * Una app que al abrirse encadena cuatro dialogos de permiso recibe cuatro negativas: la persona todavia no
 * sabe para que sirven y el sistema no vuelve a preguntar por los que marco "no volver a preguntar". El
 * permiso se pide en el momento en que hace falta —al abrir el mapa, al tocar la camara—, cuando la razon es
 * evidente.
 *
 * Es una regla de arquitectura, no de comportamiento: se comprueba leyendo que el arranque no tenga con que
 * pedir. Una prueba instrumentada no serviria, porque demostraria que HOY no se pidio nada, no que manana
 * alguien no pueda agregarlo.
 */
class NoPermissionsAtStartupTest {

    /** Lo que se ejecuta antes de que el usuario toque nada. */
    private val arranque = listOf(
        "src/main/java/mx/petmate/app/MainActivity.kt",
        "src/main/java/mx/petmate/app/PetMateApplication.kt",
    ).map(::File).filter(File::exists)

    /** Formas de pedir un permiso en Android. */
    private val formasDePedir = listOf(
        "RequestPermission",
        "RequestMultiplePermissions",
        "requestPermissions",
        "ActivityCompat.requestPermissions",
        "shouldShowRequestPermissionRationale",
    )

    @Test
    fun `el arranque no tiene con que pedir un permiso`() {
        assertTrue("No se encontro MainActivity ni la Application.", arranque.isNotEmpty())

        val ofensores = arranque.mapNotNull { archivo ->
            val texto = archivo.readText()
            val hits = formasDePedir.filter { texto.contains(it) }
            if (hits.isEmpty()) null else "${archivo.name}: ${hits.joinToString()}"
        }

        assertTrue(
            "Nada que corra al arrancar puede pedir permisos (D-16). Una tanda de dialogos al abrir se " +
                "contesta que no, y los que quedan en \"no volver a preguntar\" ya no se pueden recuperar.\n" +
                ofensores.joinToString("\n"),
            ofensores.isEmpty(),
        )
    }

    @Test
    fun `los permisos se piden desde pantallas concretas`() {
        // El contrapunto de la prueba de arriba: si nadie pidiera permisos en ninguna parte, esa pasaria por
        // la razon equivocada. Tiene que existir el mecanismo, solo que no en el arranque.
        val quienPide = File("src/main/java/mx/petmate/app/ui")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { f -> formasDePedir.any { f.readText().contains(it) } }
            .map { it.name }
            .toList()

        assertTrue(
            "Alguna pantalla debe pedir permisos; si no, esta prueba y la anterior pasan en vacio.",
            quienPide.isNotEmpty(),
        )
    }
}
