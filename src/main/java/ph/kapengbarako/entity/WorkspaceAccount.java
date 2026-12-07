package ph.kapengbarako.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

@Entity
@Table(name = "workspace_accounts", uniqueConstraints =
    @UniqueConstraint(name = "uk_workspace_accounts_username_key", columnNames = "username_key"))
public class WorkspaceAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 40)
    private String username;

    @Column(name = "full_name", length = 120)
    private String fullName;

    @Column(name = "username_key", nullable = false, length = 40)
    private String usernameKey;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "recovery_passcode_hash", length = 100)
    private String recoveryPasscodeHash;

    @Column(name = "password_recovery_token_hash", length = 64)
    private String passwordRecoveryTokenHash;

    @Column(name = "password_recovery_token_expires_at")
    private OffsetDateTime passwordRecoveryTokenExpiresAt;

    @Column(nullable = false, length = 16)
    private String role;

    @Column(nullable = false)
    private boolean enabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "workspace_account_permissions", joinColumns = @JoinColumn(name = "account_id"))
    @Column(name = "permission", nullable = false, length = 32)
    private Set<String> permissions = new LinkedHashSet<>();

    protected WorkspaceAccount() {}

    public WorkspaceAccount(String username, String usernameKey, String passwordHash, String role,
                            boolean enabled, Instant createdAt, Set<String> permissions) {
        this(username, username, usernameKey, passwordHash, null, role, enabled, createdAt, permissions);
    }

    public WorkspaceAccount(String fullName, String username, String usernameKey, String passwordHash,
                            String recoveryPasscodeHash, String role, boolean enabled, Instant createdAt,
                            Set<String> permissions) {
        this.fullName = fullName;
        this.username = username;
        this.usernameKey = usernameKey;
        this.passwordHash = passwordHash;
        this.recoveryPasscodeHash = recoveryPasscodeHash;
        this.role = role;
        this.enabled = enabled;
        this.createdAt = createdAt;
        this.permissions = new LinkedHashSet<>(permissions);
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getFullName() { return fullName; }
    public String getUsernameKey() { return usernameKey; }
    public String getPasswordHash() { return passwordHash; }
    public String getRecoveryPasscodeHash() { return recoveryPasscodeHash; }
    public String getPasswordRecoveryTokenHash() { return passwordRecoveryTokenHash; }
    public OffsetDateTime getPasswordRecoveryTokenExpiresAt() { return passwordRecoveryTokenExpiresAt; }
    public String getRole() { return role; }
    public boolean isEnabled() { return enabled; }
    public Instant getCreatedAt() { return createdAt; }
    public Set<String> getPermissions() { return Set.copyOf(permissions); }

    public void changeUsername(String username, String usernameKey) {
        this.username = username;
        this.usernameKey = usernameKey;
    }

    public void setFullName(String fullName) { this.fullName = fullName; }
    public void setRecoveryPasscodeHash(String recoveryPasscodeHash) { this.recoveryPasscodeHash = recoveryPasscodeHash; }
    public void setPasswordRecoveryGrant(String hash, OffsetDateTime expiresAt) {
        this.passwordRecoveryTokenHash = hash;
        this.passwordRecoveryTokenExpiresAt = expiresAt;
    }

    public void changePasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public void replacePermissions(Set<String> permissions) { this.permissions = new LinkedHashSet<>(permissions); }
}
