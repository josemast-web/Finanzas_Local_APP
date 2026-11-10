package app.finanzas.capture

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Synthetic bodies only. */
class UnrecognizedSmsFilterTest {
    @Test
    fun acceptsUnknownMoneyTextButNotKnownTemplatesOrSecurityCodes() {
        assertTrue(UnrecognizedSmsFilter.accept("Bancolombia: Compraste \$50,000.00 en TIENDA con tu T.Deb *1234"))
        val known = "Bancolombia: Transferiste \$6,000.00 desde tu cuenta *1234 a la cuenta *9000004321 " +
            "el 06/11/26 a las 21:31"
        assertFalse(UnrecognizedSmsFilter.accept(known))
        assertFalse(UnrecognizedSmsFilter.accept("Bancolombia: tu clave es 123456 para \$0"))
        assertFalse(UnrecognizedSmsFilter.accept("Hola, nos vemos manana"))
    }

    @Test
    fun maskKeepsAmountsAndHidesLongIdentifiersLinksAndEmails() {
        val masked = UnrecognizedSmsFilter.mask(
            "Recibiste \$50,000.00 de la cuenta 9000004321. Info www.ejemplo.co o a@b.co  llama 6045109095"
        )
        assertEquals(
            "Recibiste \$50,000.00 de la cuenta XXXXXX4321. Info [enlace] o [correo] llama XXXXXX9095",
            masked
        )
    }
}
