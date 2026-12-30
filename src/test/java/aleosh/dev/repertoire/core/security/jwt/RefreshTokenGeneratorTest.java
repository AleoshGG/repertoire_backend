package aleosh.dev.repertoire.core.security.jwt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RefreshTokenGeneratorTest {

    private RefreshTokenGenerator generator;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties(
                "0123456789abcdef0123456789abcdef0123456789abcdef",
                "repertoire-backend",
                Duration.ofMinutes(15),
                Duration.ofDays(30)
        );
        generator = new RefreshTokenGenerator(properties);
    }

    @Test
    void shouldGenerateUniqueUrlSafeTokens() {
        String token1 = generator.generateRawToken();
        String token2 = generator.generateRawToken();

        assertThat(token1).isNotBlank().doesNotContain("+", "/", "=");
        assertThat(token2).isNotBlank().isNotEqualTo(token1);
    }

    @Test
    void shouldComputeDeterministicSha256HexHash() {
        String raw = generator.generateRawToken();
        String hash1 = generator.hashToken(raw);
        String hash2 = generator.hashToken(raw);

        assertThat(hash1)
                .hasSize(64)
                .matches("^[0-9a-f]{64}$")
                .isEqualTo(hash2);
    }

    @Test
    void shouldRejectBlankTokenWhenHashing() {
        assertThatThrownBy(() -> generator.hashToken("  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldCalculateExpirationFromConfiguredDuration() {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");

        assertThat(generator.calculateExpiration(now))
                .isEqualTo(Instant.parse("2026-01-31T00:00:00Z"));
        assertThat(generator.getRefreshExpirationSeconds()).isEqualTo(Duration.ofDays(30).toSeconds());
    }
}
