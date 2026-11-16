package mana.mobile.app.data.remote.dto

import kotlinx.serialization.Serializable

/**
 * Error de la API en formato RFC 9457 (`common.yaml#Problem`). La app decide qué hacer según [code],
 * nunca según [title]; un [code] desconocido se trata según [status] (constitution P6).
 */
@Serializable
data class ProblemDto(
    val type: String = "about:blank",
    val title: String,
    val status: Int,
    val detail: String? = null,
    val instance: String? = null,
    val code: String,
    val errors: List<FieldErrorDto> = emptyList(),
)

/** Campo inválido dentro de [ProblemDto.errors] (`common.yaml#FieldError`). */
@Serializable
data class FieldErrorDto(
    val field: String,
    val code: String,
    val message: String,
)
