package mx.petmate.app.data.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import mx.petmate.app.R

/** Canal unico de avisos; el manifiesto lo usa tambien para los que pinta el sistema en segundo plano. */
const val NOTIFICATION_CHANNEL_ID = "petmate_default"

fun ensureNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    context.getSystemService(NotificationManager::class.java).createNotificationChannel(
        NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            context.getString(R.string.notifications_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT
        )
    )
}
