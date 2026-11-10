package app.finanzas.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class RouteCodecTest {
    @Test
    fun roundTripsAndFallsBackToHome() {
        val stack = listOf(Route(Dest.PENDING), Route(Dest.DETAIL, "id-1"), Route(Dest.FORM, "id-1", flag = true))
        assertEquals(stack, RouteCodec.decode(RouteCodec.encode(stack)))
        assertEquals(listOf(Route(Dest.HOME)), RouteCodec.decode("garbage"))
    }
}
