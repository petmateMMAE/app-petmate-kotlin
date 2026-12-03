package mx.petmate.app.ui.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import mx.petmate.app.R
import mx.petmate.app.domain.model.Message
import mx.petmate.app.domain.model.MessageContent
import mx.petmate.app.domain.model.MessageStatus
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Burbuja de mensaje con sus cuatro estados (spec 016, T-009). */
@RunWith(AndroidJUnit4::class)
class MessageBubbleTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)

    private fun message(status: MessageStatus, author: String = Message.AUTHOR_ME) =
        Message("m1", "c1", author, MessageContent.Text("Hola doctor"), "2026-12-01T15:30:00Z", status)

    private fun show(message: Message, onRetry: () -> Unit = {}) = compose.setContent {
        PetMateEdelTheme { MessageBubble(message, onRetry = onRetry) }
    }

    @Test
    fun un_mensaje_propio_muestra_su_texto_autor_y_cada_estado() {
        var status by mutableStateOf(MessageStatus.Pending)
        compose.setContent { PetMateEdelTheme { MessageBubble(message(status)) } }

        listOf(
            MessageStatus.Pending to R.string.chat_status_pending,
            MessageStatus.Sent to R.string.chat_status_sent,
            MessageStatus.Delivered to R.string.chat_status_delivered,
            MessageStatus.Failed to R.string.chat_status_failed,
        ).forEach { (next, label) ->
            status = next
            compose.waitForIdle()
            compose.onNodeWithText("Hola doctor").assertIsDisplayed()
            compose.onNodeWithText(text(R.string.chat_author_me), substring = true).assertIsDisplayed()
            compose.onNodeWithText(text(label), substring = true).assertExists()
        }
    }

    @Test
    fun un_mensaje_ajeno_muestra_su_autor_y_no_muestra_estado() {
        show(message(MessageStatus.Delivered, author = "vet-1"))

        compose.onNodeWithText(text(R.string.chat_author_other), substring = true).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.chat_status_delivered), substring = true).assertDoesNotExist()
    }

    @Test
    fun un_mensaje_fallido_ofrece_reintentar_y_avisa() {
        var retries = 0
        show(message(MessageStatus.Failed)) { retries++ }

        compose.onNodeWithText(text(R.string.chat_retry)).performClick()

        assertEquals(1, retries)
    }

    @Test
    fun solo_el_fallido_ofrece_reintentar() {
        show(message(MessageStatus.Sent))

        compose.onNodeWithText(text(R.string.chat_retry)).assertDoesNotExist()
    }
}
