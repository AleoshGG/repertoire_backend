package aleosh.dev.repertoire.core.security.principal;

import aleosh.dev.repertoire.core.exception.ForbiddenException;
import aleosh.dev.repertoire.core.exception.UnauthorizedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static Optional<AuthenticatedUser> getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        if (authentication.getPrincipal() instanceof AuthenticatedUser user) {
            return Optional.of(user);
        }
        return Optional.empty();
    }

    public static AuthenticatedUser requireCurrentUser() {
        return getCurrentUser()
                .orElseThrow(() -> new UnauthorizedException("Sesión no autenticada."));
    }

    public static AuthenticatedUser requireGroupAdmin() {
        AuthenticatedUser user = requireCurrentUser();
        if (!user.isAdmin()) {
            throw new ForbiddenException("Se requiere rol de administrador del grupo.", "GROUP_ADMIN_REQUIRED");
        }
        return user;
    }

    public static AuthenticatedUser requireGroupMembership(UUID targetGroupId) {
        AuthenticatedUser user = requireCurrentUser();
        if (!user.belongsToGroup(targetGroupId)) {
            throw new ForbiddenException("No perteneces al grupo solicitado.", "GROUP_ACCESS_DENIED");
        }
        return user;
    }
}
