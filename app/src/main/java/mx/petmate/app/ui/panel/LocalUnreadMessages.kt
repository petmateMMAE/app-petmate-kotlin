package mx.petmate.app.ui.panel

import androidx.compose.runtime.compositionLocalOf

/** Mensajes sin leer del negocio; lo provee el grafo y 0 mientras no se sepa. */
val LocalUnreadMessages = compositionLocalOf { 0 }
