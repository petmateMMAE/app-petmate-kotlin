package mx.petmate.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dagger.hilt.android.AndroidEntryPoint
import mx.petmate.app.ui.components.PushNoticeHost
import mx.petmate.app.ui.navigation.PetMateNavHost
import mx.petmate.app.ui.theme.PetMateEdelTheme
import mx.petmate.app.ui.theme.ThemeSettings

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    /** Enlace `petmate://` pendiente de abrir. */
    private var deepLink by mutableStateOf<String?>(null)

    /** Enlace del intent; con la app cerrada FCM entrega `category` y `targetId` como extras, sin URI. */
    private fun linkOf(intent: Intent): String? {
        intent.dataString?.let { return it }
        val id = intent.getStringExtra("targetId") ?: return null
        val section = when (intent.getStringExtra("category")) {
            "chat" -> "chat"
            "followup" -> "followup"
            "health" -> "pet"
            else -> return null
        }
        return "petmate://$section/$id"
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        linkOf(intent)?.let { deepLink = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Al recrearse la actividad el intent sigue trayendo el enlace ya abierto.
        if (savedInstanceState == null) deepLink = intent?.let(::linkOf)
        ThemeSettings.load(this)
        mx.petmate.app.ui.chat.ChatPetNames.init(this)
        enableEdgeToEdge()
        setContent {
            PetMateEdelTheme(darkTheme = ThemeSettings.darkMode ?: isSystemInDarkTheme()) {
                // Sin padding global: cada pantalla maneja sus barras del
                // sistema, asi la splash y el mapa llegan hasta arriba.
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box {
                        PetMateNavHost(deepLink = deepLink, onDeepLinkOpened = { deepLink = null })
                        PushNoticeHost(onOpen = { deepLink = it })
                    }
                }
            }
        }
    }
}
