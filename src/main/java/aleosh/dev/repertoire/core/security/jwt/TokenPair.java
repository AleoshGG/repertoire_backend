package aleosh.dev.repertoire.core.security.jwt;

public record TokenPair(
        String accessToken,
        String refreshToken,
        long accessExpiresInSeconds,
        long refreshExpiresInSeconds
) {
}
