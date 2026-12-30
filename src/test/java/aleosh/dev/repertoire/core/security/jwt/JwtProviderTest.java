package aleosh.dev.repertoire.core.security.jwt;

import aleosh.dev.repertoire.core.security.principal.AuthenticatedUser;
import aleosh.dev.repertoire.core.security.principal.GroupRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtProviderTest {

    private static final String TEST_SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef";

    private JwtProvider jwtProvider;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties(
                TEST_SECRET,
                "repertoire-backend",
                Duration.ofMinutes(15),
                Duration.ofDays(30)
        );
        jwtProvider = new JwtProvider(properties);
    }

    @Test
    void shouldGenerateAndParseAdminToken() {
        UUID userId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        AuthenticatedUser admin = new AuthenticatedUser(userId, groupId, GroupRole.ADMIN_GROUP);

        String token = jwtProvider.generateAccessToken(admin);
        Optional<AuthenticatedUser> parsed = jwtProvider.parseAccessToken(token);

        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(userId);
        assertThat(parsed.get().groupId()).isEqualTo(groupId);
        assertThat(parsed.get().role()).isEqualTo(GroupRole.ADMIN_GROUP);
        assertThat(parsed.get().isAdmin()).isTrue();
        assertThat(parsed.get().isMember()).isFalse();
        assertThat(parsed.get().hasGroup()).isTrue();
        assertThat(parsed.get().authorities())
                .extracting("authority")
                .containsExactly("ROLE_ADMIN_GROUP");
    }

    @Test
    void shouldGenerateAndParseMemberToken() {
        UUID userId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        AuthenticatedUser member = new AuthenticatedUser(userId, groupId, GroupRole.MEMBER_GROUP);

        String token = jwtProvider.generateAccessToken(member);
        Optional<AuthenticatedUser> parsed = jwtProvider.parseAccessToken(token);

        assertThat(parsed).isPresent();
        assertThat(parsed.get().role()).isEqualTo(GroupRole.MEMBER_GROUP);
        assertThat(parsed.get().isMember()).isTrue();
        assertThat(parsed.get().isAdmin()).isFalse();
        assertThat(parsed.get().authorities())
                .extracting("authority")
                .containsExactly("ROLE_MEMBER_GROUP");
    }

    @Test
    void shouldGenerateAndParseUserWithoutGroupToken() {
        UUID userId = UUID.randomUUID();
        AuthenticatedUser user = AuthenticatedUser.withoutGroup(userId);

        String token = jwtProvider.generateAccessToken(user);
        Optional<AuthenticatedUser> parsed = jwtProvider.parseAccessToken(token);

        assertThat(parsed).isPresent();
        assertThat(parsed.get().userId()).isEqualTo(userId);
        assertThat(parsed.get().groupId()).isNull();
        assertThat(parsed.get().role()).isNull();
        assertThat(parsed.get().hasGroup()).isFalse();
        assertThat(parsed.get().authorities()).isEmpty();
    }

    @Test
    void shouldRejectTokenSignedWithDifferentSecret() {
        JwtProvider otherProvider = new JwtProvider(new JwtProperties(
                "fedcba9876543210fedcba9876543210fedcba9876543210",
                "repertoire-backend",
                Duration.ofMinutes(15),
                Duration.ofDays(30)
        ));
        String token = otherProvider.generateAccessToken(AuthenticatedUser.withoutGroup(UUID.randomUUID()));

        assertThat(jwtProvider.parseAccessToken(token)).isEmpty();
    }

    @Test
    void shouldRejectExpiredToken() throws InterruptedException {
        JwtProvider shortLivedProvider = new JwtProvider(new JwtProperties(
                TEST_SECRET,
                "repertoire-backend",
                Duration.ofMillis(1),
                Duration.ofDays(30)
        ));
        String token = shortLivedProvider.generateAccessToken(AuthenticatedUser.withoutGroup(UUID.randomUUID()));
        Thread.sleep(20);

        assertThat(shortLivedProvider.parseAccessToken(token)).isEmpty();
    }

    @Test
    void shouldRejectMalformedAndBlankTokens() {
        assertThat(jwtProvider.parseAccessToken("not.a.jwt")).isEmpty();
        assertThat(jwtProvider.parseAccessToken("   ")).isEmpty();
    }

    @Test
    void shouldRejectShortJwtSecret() {
        assertThatThrownBy(() -> new JwtProperties(
                "too-short-secret",
                "repertoire-backend",
                Duration.ofMinutes(15),
                Duration.ofDays(30)
        )).isInstanceOf(IllegalArgumentException.class);
    }
}
