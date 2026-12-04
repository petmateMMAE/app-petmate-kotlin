package mx.petmate.app.ui.chat

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import mx.petmate.app.MainActivity
import mx.petmate.app.R
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.Message
import mx.petmate.app.domain.model.MessageContent
import mx.petmate.app.domain.model.MessageStatus
import mx.petmate.app.domain.moderation.ModerationApproval
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.repository.ChatRepository
import mx.petmate.app.domain.repository.PhotoRepository
import mx.petmate.app.ui.theme.PetMateEdelTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** La pantalla del chat con el ViewModel real y dobles de datos (spec 016, T-008, C-02 y C-05). */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ChatScreenTest {

    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun tearDown() {
        scenario?.close()
    }

    private class FakeChat(private val list: List<Message>) : ChatRepository {
        private val flow = MutableStateFlow(list)
        override fun observeMessages(conversationId: String): Flow<List<Message>> = flow
        override suspend fun refresh(conversationId: String) = AppResult.Success(0)
        override suspend fun send(conversationId: String, content: MessageContent): AppResult<Message> = error("no")
        override suspend fun markAsRead(conversationId: String, upToMessageId: String) = AppResult.Success(0)
        override fun observeUnreadCount(): Flow<Int> = MutableStateFlow(0)
    }

    private class FakePhotos : PhotoRepository {
        override suspend fun uploadPetPhoto(
            petId: String,
            jpeg: ByteArray,
            approval: ModerationApproval
        ): AppResult<String> = error("no")
        override suspend fun queuePetPhoto(petId: String, jpeg: ByteArray): AppResult<Unit> = error("no")
        override suspend fun petPhotoUrl(petId: String): AppResult<String> = error("no")
        override fun savedBusinessPhoto(): String? = null
        override suspend fun uploadBusinessPhoto(jpeg: ByteArray, approval: ModerationApproval): AppResult<String> =
            error("no")
        override suspend fun sendChatPhoto(
            conversationId: String,
            jpeg: ByteArray,
            approval: ModerationApproval
        ): AppResult<Unit> = error("no")
        override suspend fun chatPhotoUrl(conversationId: String, messageId: String): AppResult<String> = error("no")
    }

    private class FakeModeration : ModerationGateway {
        override suspend fun moderateText(text: String) = ModerationVerdict.Approved
        override suspend fun moderateImage(bytes: ByteArray, mimeType: String) = ModerationVerdict.Approved
        override suspend fun moderateVideo(bytes: ByteArray, mimeType: String) = ModerationVerdict.Approved
    }

    private fun message(id: String, text: String, at: String) =
        Message(id, "c1", "vet", MessageContent.Text(text), at, MessageStatus.Sent)

    private fun show(closed: Boolean) {
        val list = listOf(
            message("m1", "Mensaje del lunes", "2026-11-30T10:00:00Z"),
            message("m2", "Mensaje del martes", "2026-12-01T10:00:00Z"),
            message("m3", "Mensaje del miercoles", "2026-12-02T10:00:00Z")
        )
        val viewModel = ChatViewModel(FakeChat(list), FakePhotos(), FakeModeration())
        scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario!!.onActivity {
            it.setContent {
                PetMateEdelTheme { ChatScreen("c1", closed, onClose = {}, viewModel = viewModel) }
            }
        }
    }

    @Test
    fun el_mensaje_mas_reciente_queda_abajo() {
        show(closed = false)

        compose.onNodeWithText("Mensaje del miercoles").assertIsDisplayed()
        val oldest = compose.onNodeWithText("Mensaje del lunes").getUnclippedBoundsInRoot().top
        val newest = compose.onNodeWithText("Mensaje del miercoles").getUnclippedBoundsInRoot().top
        assertTrue("el mas reciente debe verse debajo del mas viejo", newest > oldest)
    }

    @Test
    fun un_chat_cerrado_conserva_el_historial_y_no_deja_escribir() {
        show(closed = true)

        compose.onNodeWithText("Mensaje del lunes").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.chat_closed)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.chat_send)).assertDoesNotExist()
    }
}
