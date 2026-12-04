package mx.petmate.app.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Preferencia de tema elegida en Perfil > Ajustes > Modo oscuro. `null` = seguir al sistema.
 * Se guarda en el telefono: [load] la lee al abrir la app y cada cambio se escribe al momento.
 */
object ThemeSettings {
    private const val KEY = "dark_mode"
    private var prefs: SharedPreferences? = null
    private var state by mutableStateOf<Boolean?>(null)

    var darkMode: Boolean?
        get() = state
        set(value) {
            state = value
            prefs?.edit()?.apply { if (value == null) remove(KEY) else putBoolean(KEY, value) }?.apply()
        }

    fun load(context: Context) {
        val p = context.applicationContext.getSharedPreferences("theme", Context.MODE_PRIVATE)
        prefs = p
        state = if (p.contains(KEY)) p.getBoolean(KEY, false) else null
    }
}
