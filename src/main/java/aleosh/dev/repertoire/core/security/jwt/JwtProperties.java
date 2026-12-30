package aleosh.dev.repertoire.core.security.jwt;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@ConfigurationProperties(prefix = "app.jwt")
@Validated
public record JwtProperties(
        @NotBlank String secret,
        @DefaultValue("repertoire-backend") @NotBlank String issuer,
        @DefaultValue("15m") @NotNull Duration accessExpiration,
        @DefaultValue("30d") @NotNull Duration refreshExpiration
) {

    private static final int MIN_SECRET_BYTES = 32;

    public JwtProperties {
        if (secret != null && secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException("app.jwt.secret must be at least 32 bytes (256 bits) for HS256");
        }
        if (accessExpiration != null && (accessExpiration.isZero() || accessExpiration.isNegative())) {
            throw new IllegalArgumentException("app.jwt.access-expiration must be positive");
        }
        if (refreshExpiration != null && (refreshExpiration.isZero() || refreshExpiration.isNegative())) {
            throw new IllegalArgumentException("app.jwt.refresh-expiration must be positive");
        }
    }
}
