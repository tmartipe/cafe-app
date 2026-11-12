package mana.backend.platform.web;

import java.util.Arrays;
import java.util.Optional;

/** Valor del header {@code X-Platform} (architecture.md §5). */
public enum ClientPlatform {
    ANDROID("android"),
    IOS("ios");

    private final String headerValue;

    ClientPlatform(String headerValue) {
        this.headerValue = headerValue;
    }

    public String headerValue() {
        return headerValue;
    }

    public static Optional<ClientPlatform> fromHeader(String value) {
        return Arrays.stream(values()).filter(p -> p.headerValue.equals(value)).findFirst();
    }
}
