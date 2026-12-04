package mx.petmate.app.ui.components

import mx.petmate.app.util.testDispatcherProvider
import org.junit.Assert.assertSame
import org.junit.Test

/** El selector de foto solo necesita el dispatcher de entrada y salida (spec 007, T-005). */
class PhotoPickerViewModelTest {

    @Test
    fun `entrega los dispatchers que recibe`() {
        val dispatchers = testDispatcherProvider()

        assertSame(dispatchers, PhotoPickerViewModel(dispatchers).dispatchers)
    }
}
