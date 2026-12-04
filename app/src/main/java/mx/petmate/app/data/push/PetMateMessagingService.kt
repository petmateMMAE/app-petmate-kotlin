package mx.petmate.app.data.push

import android.Manifest
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import mx.petmate.app.domain.push.ForegroundNotice
import mx.petmate.app.domain.push.ForegroundNotices
import mx.petmate.app.domain.push.NotificationCategory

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

    @Inject lateinit var foreground: ForegroundNotices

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
                    is PushRoute.Show -> deliver(
                        getString(route.notification.titleRes),
                        getString(route.notification.bodyRes),
                        linkOf(route.notification)
                    )
                    is PushRoute.Ignore -> Unit
                }
                // El backend manda solo titulo y texto: no hay destino que abrir.
                fromServer != null -> deliver(fromServer.title.orEmpty(), fromServer.body.orEmpty(), null)
            }
        }
    }

    private fun deliver(title: String, body: String, link: String?) {
        if (title.isEmpty() && body.isEmpty()) return
        if (!foreground.offer(ForegroundNotice(title, body, link))) show(title, body, link)
    }

    private fun linkOf(notification: PushNotification): String? {
        val id = notification.targetId ?: return null
        val section = when (notification.category) {
            NotificationCategory.Chat -> "chat"
            NotificationCategory.FollowUp -> "followup"
            NotificationCategory.Health -> "pet"
            NotificationCategory.News, NotificationCategory.Security -> return null
        }
        return "petmate://$section/$id"
    }

    private fun show(title: String, body: String, link: String?) {
        val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!canNotify) return

        ensureNotificationChannel(this)
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        link?.let { intent.data = Uri.parse(it) }
        val open = PendingIntent.getActivity(
            this,
            link.hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pm_bell)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(this).notify(System.currentTimeMillis().toInt(), notification)
    }
}
