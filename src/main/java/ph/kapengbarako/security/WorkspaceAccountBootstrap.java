package ph.kapengbarako.security;

import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ph.kapengbarako.entity.WorkspaceAccount;
import ph.kapengbarako.repository.WorkspaceAccountRepository;

@Component
public class WorkspaceAccountBootstrap implements ApplicationRunner {
    private final WorkspaceAccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final String configuredUsername;
    private final String configuredPassword;

    public WorkspaceAccountBootstrap(WorkspaceAccountRepository accounts, PasswordEncoder passwordEncoder,
                                     @Value("${app.security.username:owner}") String configuredUsername,
                                     @Value("${app.security.password:}") String configuredPassword) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.configuredUsername = configuredUsername;
        this.configuredPassword = configuredPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var owners = accounts.findAllByRoleOrderByCreatedAtAsc("OWNER");
        if (owners.isEmpty()) {
            if (configuredUsername == null || configuredUsername.isBlank() || configuredPassword == null
                || configuredPassword.isBlank()) {
                throw new IllegalStateException("Set OWNER_USERNAME and OWNER_PASSWORD before creating the first workspace owner.");
            }
            String configured = configuredUsername.trim();
            if (configured.length() > 40) throw new IllegalStateException("OWNER_USERNAME must fit the existing 40-character workspace username limit.");
            String key = WorkspacePermissions.usernameKey(configured);
            if (accounts.existsByUsernameKey(key)) throw new IllegalStateException("The configured owner username is already assigned to a staff account.");
            accounts.saveAndFlush(new WorkspaceAccount(configured, key, passwordEncoder.encode(configuredPassword),
                "OWNER", true, Instant.now(), java.util.Set.copyOf(WorkspacePermissions.ALL)));
            owners = accounts.findAllByRoleOrderByCreatedAtAsc("OWNER");
        }
        if (owners.size() != 1) throw new IllegalStateException("Expected exactly one Owner account; no Owner account was changed.");

        WorkspaceAccount owner = owners.getFirst();
        if (accounts.existsByUsernameKeyAndIdNot("mark", owner.getId())) {
            throw new IllegalStateException("Username Mark is already assigned to another workspace account; Owner migration was stopped.");
        }
        // Owner username is fixed at Mark. Only the username columns change; the existing password hash and ID stay intact.
        owner.changeUsername("Mark", "mark");
        accounts.save(owner);

        // Existing staff keep any page-specific grants. New default access is derived at authentication time.
        var staff = accounts.findAllByRoleOrderByCreatedAtAsc("STAFF");
        for (WorkspaceAccount account : staff) {
            if (account.getFullName() == null || account.getFullName().isBlank()) account.setFullName(account.getUsername());
            var retained = account.getPermissions().stream().filter(WorkspacePermissions.RESTRICTED_STAFF::contains)
                .collect(java.util.stream.Collectors.toSet());
            account.replacePermissions(retained);
        }
        accounts.saveAll(staff);
    }
}
