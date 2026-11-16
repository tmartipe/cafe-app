package mana.backend.dto;

/** Forma exacta de {@code AppConfig} en {@code api/openapi-mobile.yaml} (contrato 1.0.0). */
public record AppConfigResponse(
        String minSupportedVersion, String latestVersion, String storeUrl, Terms terms, Features features) {

    public record Terms(String version, String termsUrl, String privacyUrl) {}

    public record Features(boolean googleSignIn, boolean appleSignIn) {}
}
