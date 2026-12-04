package mx.petmate.app.data.push

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import mx.petmate.app.domain.push.PushTokenProvider

/**
 * Token de push desde Firebase (spec 006).
 *
 * Si la compilacion no incluyo `google-services.json`, Firebase no se inicializa y esto devuelve `null`: la app
 * arranca y funciona igual, solo sin notificaciones (D-19).
 */
class FirebasePushTokenProvider(private val context: Context) : PushTokenProvider {

    private val available: Boolean get() = FirebaseApp.getApps(context).isNotEmpty()

    override suspend fun currentToken(): String? {
        if (!available) return null
        return suspendCoroutine { continuation ->
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    continuation.resume(task.result)
                } else {
                    continuation.resumeWithException(
                        task.exception ?: IllegalStateException("sin token")
                    )
                }
            }
        }
    }

    override suspend fun deleteToken() {
        if (!available) return
        suspendCoroutine { continuation ->
            FirebaseMessaging.getInstance().deleteToken().addOnCompleteListener { continuation.resume(Unit) }
        }
    }
}
