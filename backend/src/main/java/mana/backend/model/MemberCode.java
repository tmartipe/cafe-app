package mana.backend.model;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Contenido del QR de socio: {@code CAFE1:<memberId>:<totp6>} (architecture.md §4). */
public record MemberCode(UUID memberId, String totp) {

    public static final String PREFIX = "CAFE1";
    private static final Pattern FORMAT = Pattern.compile(
            "^" + PREFIX + ":([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}):([0-9]{6})$");

    /** Vacío si el texto no tiene el formato (por ejemplo, un lector que leyó otra cosa). */
    public static Optional<MemberCode> parse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        Matcher matcher = FORMAT.matcher(raw.strip());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        return Optional.of(new MemberCode(UUID.fromString(matcher.group(1)), matcher.group(2)));
    }

    @Override
    public String toString() {
        return "MemberCode[memberId=" + memberId + "]"; // el TOTP no va a los logs
    }
}
