package mx.petmate.app.ui.navigation

private val LINK = Regex("^petmate://(pet|chat|followup|map)(?:/([A-Za-z0-9-]{1,64}))?/?$")

/**
 * Ruta de un enlace `petmate://<seccion>/<id>` (spec 006, T-006 y Q-07): `pet/<mascota>`, `chat/<conversacion>`,
 * `followup/<consulta>` y `map`. Lo que no se reconoce abre el inicio. El enlace puede venir de otra app: solo se
 * aceptan ids simples y los datos siguen protegidos por el backend.
 */
fun routeForLink(link: String): String {
    val match = LINK.matchEntire(link.trim()) ?: return Route.MAP
    val (section, id) = match.destructured
    if (id.isEmpty()) return Route.MAP
    return when (section) {
        "pet" -> Route.carnet(id)
        "chat" -> Route.chat(id)
        "followup" -> Route.consultation(id)
        else -> Route.MAP
    }
}
