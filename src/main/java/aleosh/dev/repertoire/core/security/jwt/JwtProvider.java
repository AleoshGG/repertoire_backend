package aleosh.dev.repertoire.core.security.jwt;

import aleosh.dev.repertoire.core.security.principal.AuthenticatedUser;
import aleosh.dev.repertoire.core.security.principal.GroupRole;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import java.util.UUID;

@Component
public class JwtProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtProvider.class);

    private static final String CLAIM_TOKEN_TYPE = "type";
    private static final String CLAIM_GROUP_ID = "groupId";
    private static final String CLAIM_ROLE = "role";
    private static final String TOKEN_TYPE_ACCESS = "access";

    private final JwtProperties properties;
    private final SecretKey secretKey;

    public JwtProvider(JwtProperties properties) {
        this.properties = properties;
        this.secretKey = Keys.hmacShaKeyFor(properties.secret().getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(AuthenticatedUser user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(properties.accessExpiration());

        var builder = Jwts.builder()
                .issuer(properties.issuer())
                .subject(user.userId().toString())
                .claim(CLAIM_TOKEN_TYPE, TOKEN_TYPE_ACCESS)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt));

        if (user.hasGroup()) {
            builder.claim(CLAIM_GROUP_ID, user.groupId().toString());
            builder.claim(CLAIM_ROLE, user.role().dbValue());
        }

        return builder
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    public Optional<AuthenticatedUser> parseAccessToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .requireIssuer(properties.issuer())
                    .require(CLAIM_TOKEN_TYPE, TOKEN_TYPE_ACCESS)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String subject = claims.getSubject();
            if (subject == null || subject.isBlank()) {
                return Optional.empty();
            }

            UUID userId = UUID.fromString(subject);
            String groupIdClaim = claims.get(CLAIM_GROUP_ID, String.class);
            String roleClaim = claims.get(CLAIM_ROLE, String.class);

            if (groupIdClaim == null && roleClaim == null) {
                return Optional.of(AuthenticatedUser.withoutGroup(userId));
            }
            if (groupIdClaim == null || roleClaim == null) {
                log.warn("Rejected JWT with inconsistent groupId/role claims for user {}", userId);
                return Optional.empty();
            }

            UUID groupId = UUID.fromString(groupIdClaim);
            Optional<GroupRole> role = GroupRole.fromClaim(roleClaim);
            if (role.isEmpty()) {
                log.warn("Rejected JWT with unknown role '{}' for user {}", roleClaim, userId);
                return Optional.empty();
            }

            return Optional.of(new AuthenticatedUser(userId, groupId, role.get()));
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("Invalid JWT access token: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public long getAccessExpirationSeconds() {
        return properties.accessExpiration().toSeconds();
    }
}
