package mx.petmate.app.data.remote

import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec 012, T-005: el backend no tiene endpoint de resumen, así que la app no debe declarar uno. */
class NoDashboardEndpointTest {

    private fun existe(nombre: String) = runCatching { Class.forName(nombre) }.isSuccess

    @Test
    fun `no existe un servicio ni un DTO de resumen del panel`() {
        val base = "mx.petmate.app.data.remote"
        assertTrue(!existe("$base.DashboardApiService"))
        assertTrue(!existe("$base.dto.DashboardDto"))
    }
}
