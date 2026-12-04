package mx.petmate.app.ui.seguimiento

import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import mx.petmate.app.R
import mx.petmate.app.core.result.AppError
import mx.petmate.app.core.result.AppResult
import mx.petmate.app.domain.model.FollowUpStatus
import mx.petmate.app.domain.model.Followup
import mx.petmate.app.domain.model.FollowupNote
import mx.petmate.app.domain.moderation.ModerationGateway
import mx.petmate.app.domain.moderation.ModerationRejection
import mx.petmate.app.domain.moderation.ModerationVerdict
import mx.petmate.app.domain.repository.VeterinaryRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Pantalla de seguimiento: abrir, cambiar estado, notas y errores (spec 015, T-009, C-01 a C-07). */
@OptIn(ExperimentalCoroutinesApi::class)
class FollowUpViewModelTest {

    private val repository: VeterinaryRepository = mockk(relaxed = true)
    private val dispatcher = UnconfinedTestDispatcher()
    private val moderation: ModerationGateway = mockk()
    private lateinit var viewModel: FollowUpViewModel

    private fun followup(status: String, notes: List<FollowupNote> = emptyList()) = Followup(
        id = "f-1",
        consultationId = "c-1",
        petId = "p-1",
        petName = "Luna",
        status = status,
        nextReviewOn = null,
        isOverdue = false,
        notes = notes,
        conversationId = null,
        createdAt = null,
        updatedAt = null
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        coEvery { moderation.moderateText(any()) } returns ModerationVerdict.Approved
        viewModel = FollowUpViewModel(repository, moderation)
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `sin seguimiento ofrece abrirlo`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(null)

        viewModel.load("c-1")

        assertNull(viewModel.state.value.followup)
        assertEquals(false, viewModel.state.value.isLoading)
    }

    @Test
    fun `abrir manda los dias escritos y muestra el seguimiento en tratamiento`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(null)
        coEvery { repository.createFollowup("c-1", 7) } returns AppResult.Success(followup("Treating"))
        viewModel.load("c-1")

        viewModel.onReviewDays("7")
        viewModel.open()

        assertEquals(FollowUpStatus.Treating, viewModel.state.value.status)
        assertEquals(listOf(FollowUpStatus.Improving, FollowUpStatus.Discharged), viewModel.state.value.nextOptions)
    }

    @Test
    fun `dias fuera de rango no llegan al servidor`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(null)
        viewModel.load("c-1")

        viewModel.onReviewDays("400")
        viewModel.open()

        assertEquals(R.string.followup_error_days, viewModel.state.value.error)
        coVerify(exactly = 0) { repository.createFollowup(any(), any()) }
    }

    @Test
    fun `dar de alta cierra el seguimiento y ya no ofrece cambios`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(followup("Improving"))
        coEvery { repository.updateFollowup("f-1", "Discharged", null) } returns
            AppResult.Success(followup("Discharged"))
        viewModel.load("c-1")

        viewModel.changeTo(FollowUpStatus.Discharged)

        assertTrue(viewModel.state.value.isClosed)
        assertTrue(viewModel.state.value.nextOptions.isEmpty())
    }

    @Test
    fun `una nota vacia no se manda`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(followup("Treating"))
        viewModel.load("c-1")

        viewModel.onNote("   ")
        viewModel.addNote()

        assertEquals(R.string.followup_error_note, viewModel.state.value.error)
        coVerify(exactly = 0) { repository.addFollowupNote(any(), any()) }
    }

    @Test
    fun `una nota se agrega y el campo se limpia`() {
        val withNote = followup("Treating", listOf(FollowupNote("2026-11-17T10:00:00Z", "Come mejor")))
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(followup("Treating"))
        coEvery { repository.addFollowupNote("f-1", "Come mejor") } returns AppResult.Success(withNote)
        viewModel.load("c-1")

        viewModel.onNote("  Come mejor ")
        viewModel.addNote()

        assertEquals("", viewModel.state.value.note)
        assertEquals(1, viewModel.state.value.followup?.notes?.size)
    }

    @Test
    fun `un error de red se muestra sin perder lo escrito`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(followup("Treating"))
        coEvery { repository.addFollowupNote(any(), any()) } returns AppResult.Failure(AppError.Network)
        viewModel.load("c-1")

        viewModel.onNote("Come mejor")
        viewModel.addNote()

        assertEquals(R.string.followup_error_network, viewModel.state.value.error)
        assertEquals("Come mejor", viewModel.state.value.note)
    }

    @Test
    fun `una nota rechazada se explica y se conserva escrita`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(followup("Treating"))
        coEvery { moderation.moderateText(any()) } returns
            ModerationVerdict.Rejected(ModerationRejection.ContentNotAllowed)
        viewModel.load("c-1")

        viewModel.onNote("texto")
        viewModel.addNote()

        assertEquals(R.string.moderation_content_not_allowed, viewModel.state.value.error)
        assertEquals("texto", viewModel.state.value.note)
        coVerify(exactly = 0) { repository.addFollowupNote(any(), any()) }
    }

    @Test
    fun `el dueno solo lee, no abre ni cambia ni anota`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(followup("Treating"))
        viewModel.load("c-1", canEdit = false)

        viewModel.changeTo(FollowUpStatus.Improving)
        viewModel.onNote("texto")
        viewModel.addNote()
        viewModel.open()

        assertEquals(false, viewModel.state.value.canEdit)
        coVerify(exactly = 0) { repository.updateFollowup(any(), any(), any()) }
        coVerify(exactly = 0) { repository.addFollowupNote(any(), any()) }
        coVerify(exactly = 0) { repository.createFollowup(any(), any()) }
    }

    @Test
    fun `abrir la misma consulta dos veces pide el seguimiento una sola vez`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(followup("Treating"))

        viewModel.load("c-1")
        viewModel.load("c-1")

        coVerify(exactly = 1) { repository.getFollowupByConsultation("c-1") }
    }

    @Test
    fun `si la carga falla deja el aviso de red y apaga la carga`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Failure(AppError.Network)

        viewModel.load("c-1")

        assertEquals(R.string.followup_error_network, viewModel.state.value.error)
        assertEquals(false, viewModel.state.value.isLoading)
    }

    @Test
    fun `abrir o cambiar estado sin nada cargado no llama al servidor`() {
        viewModel.open()
        viewModel.changeTo(FollowUpStatus.Treating)

        coVerify(exactly = 0) { repository.createFollowup(any(), any()) }
        coVerify(exactly = 0) { repository.updateFollowup(any(), any(), any()) }
    }

    @Test
    fun `unos dias fuera de rango no salen del telefono`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(null)
        viewModel.load("c-1")

        viewModel.onReviewDays("999")
        viewModel.open()

        assertEquals(R.string.followup_error_days, viewModel.state.value.error)
        coVerify(exactly = 0) { repository.createFollowup(any(), any()) }
    }

    @Test
    fun `si abrir falla en el servidor avisa de red`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(null)
        coEvery { repository.createFollowup("c-1", null) } returns AppResult.Failure(AppError.Network)
        viewModel.load("c-1")

        viewModel.open()

        assertEquals(R.string.followup_error_network, viewModel.state.value.error)
    }

    @Test
    fun `una nota sin validar por falta de servicio avisa que no se pudo validar`() {
        coEvery { repository.getFollowupByConsultation("c-1") } returns AppResult.Success(followup("Treating"))
        coEvery { moderation.moderateText(any()) } returns ModerationVerdict.NotValidated
        viewModel.load("c-1")

        viewModel.onNote("revisar en una semana")
        viewModel.addNote()

        assertEquals(R.string.moderation_not_validated, viewModel.state.value.error)
    }
}
