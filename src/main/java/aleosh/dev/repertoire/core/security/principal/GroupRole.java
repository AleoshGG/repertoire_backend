package aleosh.dev.repertoire.core.security.principal;

import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;

public enum GroupRole {

    ADMIN_GROUP("admin_group", "ROLE_ADMIN_GROUP"),
    MEMBER_GROUP("member_group", "ROLE_MEMBER_GROUP");

    private final String dbValue;
    private final String authority;

    GroupRole(String dbValue, String authority) {
        this.dbValue = dbValue;
        this.authority = authority;
    }

    public String dbValue() {
        return dbValue;
    }

    public String authority() {
        return authority;
    }

    public static Optional<GroupRole> fromClaim(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return Optional.empty();
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("role_")) {
            normalized = normalized.substring("role_".length());
        }
        for (GroupRole role : values()) {
            if (role.dbValue.equals(normalized)) {
                return Optional.of(role);
            }
        }
        return Optional.empty();
    }
}
