package mx.petmate.app.ui.navigation

private val LINK = Regex("^petmate://(pet|chat|followup|map)(?:/([A-Za-z0-9-]{1,64}))?/?$")

/**
 * Destino de un enlace `petmate://<seccion>/<id>` (spec 006, T-006 y Q-07): `pet/<mascota>`, `chat/<conversacion>`,
 * `followup/<consulta>` y `map`. Lo que no se reconoce abre el inicio. El enlace puede venir de otra app: solo se
 * aceptan ids simples y los datos siguen protegidos por el backend.
 */
fun routeForLink(link: String): Any {
    val match = LINK.matchEntire(link.trim()) ?: return Route.Map
    val (section, id) = match.destructured
    if (id.isEmpty()) return Route.Map
    return when (section) {
        "pet" -> Route.Carnet(id)
        "chat" -> Route.Chat(id)
        "followup" -> Route.Consultation(id)
        else -> Route.Map
    }
}
