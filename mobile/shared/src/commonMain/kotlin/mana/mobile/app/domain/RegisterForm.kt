package mana.mobile.app.domain

/** Campos del formulario de registro que pueden tener error. */
enum class RegisterField { FIRST_NAME, EMAIL, PASSWORD, TERMS }

/**
 * Formulario de registro (AUTH-R1). La validación replica la del backend para avisar antes de enviar;
 * el backend vuelve a validar igual.
 */
data class RegisterForm(
    val firstName: String = "",
    val email: String = "",
    val password: String = "",
    val acceptedTerms: Boolean = false,
) {
    fun errors(): Set<RegisterField> = buildSet {
        val name = firstName.trim()
        if (name.isEmpty() || name.length > MAX_NAME) add(RegisterField.FIRST_NAME)
        if (!isValidEmail(email.trim())) add(RegisterField.EMAIL)
        if (password.length !in MIN_PASSWORD..MAX_PASSWORD) add(RegisterField.PASSWORD)
        if (!acceptedTerms) add(RegisterField.TERMS)
    }

    override fun toString() = "RegisterForm(acceptedTerms=$acceptedTerms)" // AUTH-NF3

    companion object {
        const val MAX_NAME = 80
        const val MIN_PASSWORD = 8
        const val MAX_PASSWORD = 128
        private const val MAX_EMAIL = 254
        private val EMAIL = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

        fun isValidEmail(email: String) = email.length <= MAX_EMAIL && EMAIL.matches(email)

        /** Campo del contrato (`errors[].field`) → campo del formulario. */
        fun fieldOf(apiField: String): RegisterField? = when (apiField) {
            "firstName" -> RegisterField.FIRST_NAME
            "email" -> RegisterField.EMAIL
            "password" -> RegisterField.PASSWORD
            "acceptedTermsVersion" -> RegisterField.TERMS
            else -> null
        }
    }
}
