package app.finanzas.ui

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

// UI-08: drafts belong to one route and disappear when the owner leaves it.
class FormMemoryTest {
    @Test
    fun draftsAreKeptPerFormUntilCleared() {
        val memory = FormMemory()
        memory.write("FORM", mapOf("amount" to listOf("12.000")))
        assertEquals(listOf<Any?>("12.000"), memory.read("FORM")?.get("amount"))
        assertNull(memory.read("ACCOUNT_FORM"))
        memory.clear()
        assertNull(memory.read("FORM"))
    }
}
