package mana.backend.platform.web;

/** Un campo inválido dentro de {@code Problem.errors} (contrato: {@code common.yaml#FieldError}). */
public record FieldErrorView(String field, String code, String message) {}
