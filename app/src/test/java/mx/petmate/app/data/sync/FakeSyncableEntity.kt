package mx.petmate.app.data.sync

import mx.petmate.app.domain.sync.SyncAction
import mx.petmate.app.domain.sync.SyncEntityRef
import mx.petmate.app.domain.sync.SyncEntityType
import mx.petmate.app.domain.sync.SyncableEntity

/**
 * Entidad de prueba con la forma de una mascota (spec 005, T-010).
 *
 * **Existe para demostrar que el motor no depende de 007 ni de 008** (plan 005, principio 3). Si el
 * recorrido de extremo a extremo usara la `Pet` de verdad, la prueba pasaria igual y no probaria
 * nada de eso: cualquier acoplamiento del motor con el modelo real quedaria escondido. Con esta
 * entidad, que no conoce nadie mas, el motor solo puede funcionar a traves de `SyncableEntity`.
 *
 * Es deliberadamente mas pobre que una mascota: nombre, peso y marca de tiempo. Con eso alcanza
 * para crear, editar y borrar, que es lo que el recorrido necesita.
 */
data class FakeSyncableEntity(
    val id: String,
    val nombre: String,
    val pesoKg: Double? = null,
    override val updatedAtMillis: Long,
    override val parent: SyncEntityRef? = null,
    /**
     * Que tipo dice ser.
     *
     * Por omision `Pet` porque el recorrido imita una mascota y el grafo de dependencias la pone en
     * el nivel raiz. Se deja cambiable para las pruebas que necesitan un hijo (una vacuna) y
     * comprobar que el padre sale primero.
     */
    val tipo: SyncEntityType = SyncEntityType.Pet,
) : SyncableEntity {

    override val ref: SyncEntityRef get() = SyncEntityRef(tipo, id)

    /**
     * Cuerpo de la peticion.
     *
     * Se arma a mano y no con kotlinx.serialization a proposito: lo que la prueba necesita verificar
     * es **que viaja** y que un borrado no lleva datos, no como se serializa. Un `@Serializable`
     * aqui solo agregaria una pieza que tambien podria fallar.
     *
     * El borrado manda solo el id: no tiene sentido enviar el nombre y el peso de algo que se esta
     * eliminando, y menos aun datos clinicos (R-12).
     */
    override fun serialize(action: SyncAction): String = when (action) {
        SyncAction.Delete -> """{"id":"$id"}"""
        else -> {
            val peso = pesoKg?.let { ""","pesoKg":$it""" }.orEmpty()
            """{"id":"$id","nombre":"$nombre"$peso,"updatedAt":$updatedAtMillis}"""
        }
    }
}
