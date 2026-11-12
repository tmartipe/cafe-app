/**
 * Rate limiting reutilizable (SCRUM-26). Uso típico desde un módulo:
 * {@code rateLimiter.consume(RateLimitKey.of("login", email, ip), 5, Duration.ofMinutes(1))}.
 */
@NamedInterface("ratelimit")
package mana.backend.platform.ratelimit;

import org.springframework.modulith.NamedInterface;
