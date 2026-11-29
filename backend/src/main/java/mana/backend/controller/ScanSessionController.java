package mana.backend.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import mana.backend.dto.ScanSessionRequest;
import mana.backend.dto.ScanSessionResponse;
import mana.backend.service.ScanSessionService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Sesiones de escaneo del socio en caja ({@code openapi-admin.yaml}, tag {@code loyalty}). Rol mínimo: STAFF. */
@RestController
@RequestMapping("/api/admin/v1/scan-sessions")
class ScanSessionController {

    private final ScanSessionService scanSessions;

    ScanSessionController(ScanSessionService scanSessions) {
        this.scanSessions = scanSessions;
    }

    /** {@code openScanSession} (PTS-R3–R5). */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ScanSessionResponse open(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ScanSessionRequest request) {
        UUID staffId = UUID.fromString(jwt.getSubject());
        return ScanSessionResponse.from(request.code() != null
                ? scanSessions.openWithCode(staffId, request.code())
                : scanSessions.openManual(staffId, request.memberNumber()));
    }

    /** {@code getScanSession}. */
    @GetMapping("/{scanSessionId}")
    ScanSessionResponse get(@PathVariable UUID scanSessionId) {
        return ScanSessionResponse.from(scanSessions.get(scanSessionId));
    }
}
