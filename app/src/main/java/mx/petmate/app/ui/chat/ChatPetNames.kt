package mx.petmate.app.ui.chat

import android.content.Context
import android.content.SharedPreferences

/**
 * Mascota de cada conversacion. El backend no la devuelve en el resumen del chat, asi que se recuerda al abrir
 * el seguimiento (que si trae `petName`) y se usa en la lista de chats y en el encabezado del chat.
 */
object ChatPetNames {
    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("chat_pets", Context.MODE_PRIVATE)
    }

    fun put(conversationId: String, petName: String) {
        if (petName.isNotBlank()) prefs?.edit()?.putString(conversationId, petName)?.apply()
    }

    fun get(conversationId: String): String? = prefs?.getString(conversationId, null)
}
