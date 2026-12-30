package aleosh.dev.repertoire.core;

import aleosh.dev.repertoire.core.api.BaseResponse;
import aleosh.dev.repertoire.core.exception.GlobalExceptionHandler;
import aleosh.dev.repertoire.core.exception.ResourceNotFoundException;
import aleosh.dev.repertoire.core.security.config.SecurityConfig;
import aleosh.dev.repertoire.core.security.filter.JwtAuthenticationFilter;
import aleosh.dev.repertoire.core.security.handler.RestAccessDeniedHandler;
import aleosh.dev.repertoire.core.security.handler.RestAuthenticationEntryPoint;
import aleosh.dev.repertoire.core.security.jwt.JwtProvider;
import aleosh.dev.repertoire.core.security.principal.AuthenticatedUser;
import aleosh.dev.repertoire.core.security.principal.GroupRole;
import aleosh.dev.repertoire.core.security.principal.SecurityUtils;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = CoreSecurityAndExceptionWebMvcTest.TestEndpointsController.class)
@Import({
        SecurityConfig.class,
        JwtProvider.class,
        JwtAuthenticationFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class,
        CoreSecurityAndExceptionWebMvcTest.TestEndpointsController.class
})
@TestPropertySource(properties = {
        "app.jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef",
        "app.jwt.issuer=repertoire-backend",
        "app.jwt.access-expiration=15m",
        "app.jwt.refresh-expiration=30d"
})
class CoreSecurityAndExceptionWebMvcTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProvider jwtProvider;

    @Test
    void publicAuthRouteShouldAllowAnonymousAccess() throws Exception {
        mockMvc.perform(get("/auth/ping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.status").value(200))
                .andExpect(jsonPath("$.data").value("pong"));
    }

    @Test
    void protectedRouteWithoutTokenShouldReturnRfc9457Unauthorized() throws Exception {
        mockMvc.perform(get("/test/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.instance").value("/test/me"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void protectedRouteWithInvalidTokenShouldReturnRfc9457Unauthorized() throws Exception {
        mockMvc.perform(get("/test/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void adminEndpointShouldAllowAdminGroupAndExposePrincipal() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID groupId = UUID.randomUUID();
        String token = jwtProvider.generateAccessToken(new AuthenticatedUser(userId, groupId, GroupRole.ADMIN_GROUP));

        mockMvc.perform(get("/test/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.userId").value(userId.toString()))
                .andExpect(jsonPath("$.data.groupId").value(groupId.toString()))
                .andExpect(jsonPath("$.data.admin").value(true));
    }

    @Test
    void adminEndpointShouldForbidMemberGroupWithRfc9457Problem() throws Exception {
        String token = jwtProvider.generateAccessToken(
                new AuthenticatedUser(UUID.randomUUID(), UUID.randomUUID(), GroupRole.MEMBER_GROUP)
        );

        mockMvc.perform(get("/test/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void userWithoutGroupShouldAccessAuthenticatedRouteButNotAdminRoute() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = jwtProvider.generateAccessToken(AuthenticatedUser.withoutGroup(userId));

        mockMvc.perform(get("/test/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(userId.toString()))
                .andExpect(jsonPath("$.data.hasGroup").value(false));

        mockMvc.perform(get("/test/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void domainExceptionShouldMapToRfc9457ProblemDetail() throws Exception {
        String token = jwtProvider.generateAccessToken(AuthenticatedUser.withoutGroup(UUID.randomUUID()));

        mockMvc.perform(get("/test/not-found")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("SONG_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Canto no encontrado"));
    }

    @Test
    void validationErrorShouldReturnBadRequestWithErrorsList() throws Exception {
        String token = jwtProvider.generateAccessToken(AuthenticatedUser.withoutGroup(UUID.randomUUID()));

        mockMvc.perform(post("/test/validate")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0]").value(containsString("name")));
    }

    @Test
    void dataIntegrityViolationShouldMapConstraintWithoutLeakingSql() throws Exception {
        String token = jwtProvider.generateAccessToken(AuthenticatedUser.withoutGroup(UUID.randomUUID()));

        mockMvc.perform(get("/test/conflict")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.code").value("INVITE_CODE_CONFLICT"))
                .andExpect(jsonPath("$.detail").value(not(containsString("SELECT"))));
    }

    @Test
    void unexpectedExceptionShouldNotLeakInternalMessage() throws Exception {
        String token = jwtProvider.generateAccessToken(AuthenticatedUser.withoutGroup(UUID.randomUUID()));

        mockMvc.perform(get("/test/boom")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value("INTERNAL_SERVER_ERROR"))
                .andExpect(jsonPath("$.detail").value(not(containsString("secret-internal-failure"))));
    }

    record SamplePayload(@NotBlank String name) {
    }

    @RestController
    static class TestEndpointsController {

        @GetMapping("/auth/ping")
        ResponseEntity<BaseResponse<String>> ping() {
            return BaseResponse.ok("pong", "OK");
        }

        @GetMapping("/test/me")
        ResponseEntity<BaseResponse<Map<String, Object>>> me(@AuthenticationPrincipal AuthenticatedUser user) {
            AuthenticatedUser fromUtils = SecurityUtils.requireCurrentUser();
            return BaseResponse.ok(Map.of(
                    "userId", fromUtils.userId().toString(),
                    "hasGroup", user.hasGroup()
            ), "Sesión activa");
        }

        @PreAuthorize("hasRole('ADMIN_GROUP')")
        @GetMapping("/test/admin")
        ResponseEntity<BaseResponse<Map<String, Object>>> adminOnly(@AuthenticationPrincipal AuthenticatedUser user) {
            return BaseResponse.ok(Map.of(
                    "userId", user.userId().toString(),
                    "groupId", user.groupId().toString(),
                    "admin", user.isAdmin()
            ), "Acceso concedido");
        }

        @GetMapping("/test/not-found")
        void notFound() {
            throw new ResourceNotFoundException("Canto no encontrado", "SONG_NOT_FOUND");
        }

        @PostMapping("/test/validate")
        ResponseEntity<BaseResponse<String>> validate(@Valid @RequestBody SamplePayload payload) {
            return BaseResponse.ok(payload.name(), "Válido");
        }

        @GetMapping("/test/conflict")
        void conflict() {
            throw new DataIntegrityViolationException(
                    "could not execute statement",
                    new RuntimeException("ERROR: duplicate key value violates unique constraint \"uq_groups_invite_code\" (SELECT * FROM groups)")
            );
        }

        @GetMapping("/test/boom")
        void boom() {
            throw new IllegalStateException("secret-internal-failure");
        }
    }
}
