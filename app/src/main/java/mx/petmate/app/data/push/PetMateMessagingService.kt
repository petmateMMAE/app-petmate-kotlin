package mx.petmate.app.data.push

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import mx.petmate.app.MainActivity
import mx.petmate.app.R
import mx.petmate.app.core.coroutines.DispatcherProvider

/**
 * Recibe el token y los mensajes de Firebase (spec 006).
 *
 * Con la app en segundo plano, FCM pinta por su cuenta el `notification` que manda el backend. Esto cubre lo que
 * llega con la app abierta: si trae `data` con categoria pasa por [PushMessageRouter] (preferencias y duplicados);
 * si solo trae `notification` (el backend aun no manda `data`), se muestra tal cual, porque el backend ya aplico
 * las preferencias del usuario antes de enviar.
 */
@AndroidEntryPoint
class PetMateMessagingService : FirebaseMessagingService() {

    @Inject lateinit var registrar: PushRegistrar

    @Inject lateinit var router: PushMessageRouter

    @Inject lateinit var dispatchers: DispatcherProvider

    private val job = SupervisorJob()
    private val scope get() = CoroutineScope(job + dispatchers.io)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onNewToken(token: String) {
        scope.launch { registrar.register() }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        scope.launch {
            val data = message.data
            val fromServer = message.notification
            when {
                data.isNotEmpty() -> when (val route = router.route(data)) {
                    is PushRoute.Show -> show(getString(route.notification.titleRes), getString(route.notification.bodyRes))
                    is PushRoute.Ignore -> Unit
                }
                fromServer != null -> show(fromServer.title.orEmpty(), fromServer.body.orEmpty())
            }
        }
    }

    private fun show(title: String, body: String) {
        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!canNotify || (title.isEmpty() && body.isEmpty())) return

        ensureChannel()
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pm_bell)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(this).notify(System.currentTimeMillis().toInt(), notification)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.notifications_channel_name), NotificationManager.IMPORTANCE_DEFAULT),
        )
    }

    private companion object {
        const val CHANNEL_ID = "petmate_default"
    }
}
