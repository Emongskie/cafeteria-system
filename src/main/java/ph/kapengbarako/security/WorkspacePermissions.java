package ph.kapengbarako.security;

import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class WorkspacePermissions {
    public static final List<String> DEFAULT_STAFF = List.of("DASHBOARD", "HISTORY", "REPORTS", "CUSTOMERS", "ACCOUNT");
    public static final List<String> RESTRICTED_STAFF = List.of("ORDERS", "PRODUCTS", "INVENTORY", "SUPPLIES", "SETTINGS");
    public static final List<String> ALL = List.of(
        "DASHBOARD", "ORDERS", "HISTORY", "PRODUCTS", "INVENTORY", "SUPPLIES", "REPORTS", "CUSTOMERS", "SETTINGS");

    private WorkspacePermissions() {}

    public static String usernameKey(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    public static Set<String> normalize(Set<String> permissions) {
        if (permissions == null) return Set.of();
        var normalized = new java.util.LinkedHashSet<String>();
        for (String permission : permissions) {
            if (permission == null) continue;
            String value = permission.trim().toUpperCase(Locale.ROOT);
            if (!ALL.contains(value)) {
                throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Choose valid workspace permissions");
            }
            normalized.add(value);
        }
        return Set.copyOf(normalized);
    }

    public static Set<String> normalizeRestricted(Set<String> permissions) {
        Set<String> normalized = normalize(permissions);
        if (!RESTRICTED_STAFF.containsAll(normalized)) {
            throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST, "Only restricted staff page permissions may be changed");
        }
        return normalized;
    }
}
