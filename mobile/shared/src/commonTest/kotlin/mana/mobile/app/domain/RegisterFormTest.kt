package mana.mobile.app.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** AUTH-R1: la app avisa antes de enviar lo mismo que rechazaría el backend. */
class RegisterFormTest {

    private val valid = RegisterForm("Ana", "ana@example.com", "una-contraseña", acceptedTerms = true)

    @Test
    fun validFormHasNoErrors() {
        assertTrue(valid.errors().isEmpty())
        assertTrue(valid.copy(firstName = "  Ana  ", email = " ana@example.com ").errors().isEmpty(), "se recortan espacios")
    }

    @Test
    fun eachFieldIsValidated() {
        assertEquals(setOf(RegisterField.FIRST_NAME), valid.copy(firstName = "   ").errors())
        assertEquals(setOf(RegisterField.FIRST_NAME), valid.copy(firstName = "a".repeat(81)).errors())
        assertEquals(setOf(RegisterField.EMAIL), valid.copy(email = "ana@example").errors())
        assertEquals(setOf(RegisterField.EMAIL), valid.copy(email = "a".repeat(250) + "@x.com").errors())
        assertEquals(setOf(RegisterField.PASSWORD), valid.copy(password = "1234567").errors())
        assertEquals(setOf(RegisterField.PASSWORD), valid.copy(password = "a".repeat(129)).errors())
        assertEquals(setOf(RegisterField.TERMS), valid.copy(acceptedTerms = false).errors())
    }

    @Test
    fun mapsContractFields() {
        assertEquals(RegisterField.EMAIL, RegisterForm.fieldOf("email"))
        assertEquals(RegisterField.FIRST_NAME, RegisterForm.fieldOf("firstName"))
        assertEquals(null, RegisterForm.fieldOf("device.installationId"))
    }

    @Test
    fun neverPrintsThePassword() {
        assertTrue("una-contraseña" !in valid.toString() && "ana@example.com" !in valid.toString())
    }
}
