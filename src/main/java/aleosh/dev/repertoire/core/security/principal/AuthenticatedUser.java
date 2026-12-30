package aleosh.dev.repertoire.core.security.principal;

import org.jspecify.annotations.Nullable;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        @Nullable UUID groupId,
        @Nullable GroupRole role
) {

    public AuthenticatedUser {
        Objects.requireNonNull(userId, "userId must not be null");
        if ((groupId == null) != (role == null)) {
            throw new IllegalArgumentException("groupId and role must both be null or both be non-null");
        }
    }

    public static AuthenticatedUser withoutGroup(UUID userId) {
        return new AuthenticatedUser(userId, null, null);
    }

    public boolean hasGroup() {
        return groupId != null && role != null;
    }

    public boolean isAdmin() {
        return role == GroupRole.ADMIN_GROUP;
    }

    public boolean isMember() {
        return role == GroupRole.MEMBER_GROUP;
    }

    public boolean belongsToGroup(@Nullable UUID targetGroupId) {
        return groupId != null && groupId.equals(targetGroupId);
    }

    public Collection<? extends GrantedAuthority> authorities() {
        if (role == null) {
            return List.of();
        }
        return List.of(new SimpleGrantedAuthority(role.authority()));
    }
}
