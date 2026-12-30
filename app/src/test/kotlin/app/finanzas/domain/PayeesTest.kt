package app.finanzas.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PayeesTest {
    @Test
    fun matchesWholeBrandTokensOnly() {
        assertEquals(PayeeBrand.APORTES, PayeeBrand.identify("aportes en línea S.A."))
        assertEquals(PayeeBrand.MERCADO_PAGO, PayeeBrand.identify("MERCADO*PAGO"))
        assertEquals(PayeeBrand.D1, PayeeBrand.identify("Tiendas D1"))
        assertEquals(PayeeBrand.UBER, PayeeBrand.identify("UBER *TRIP"))
        assertNull(PayeeBrand.identify("UBER P."))
        assertNull(PayeeBrand.identify("CLUBER"))
        assertNull(PayeeBrand.identify("D10"))
        assertNull(PayeeBrand.identify("FIDEICOMISOS SOCIEDAD FIDUCIAR"))
        assertNull(PayeeBrand.identify("MERCADOPAGO * RAPPI"))
        assertNull(PayeeBrand.identify(null))
        assertEquals("AP", PayeeBrand.initials("Ana P."))
    }
}
