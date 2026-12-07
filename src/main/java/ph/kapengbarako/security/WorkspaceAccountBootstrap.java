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
        // The environment-backed account is imported once. Existing DB credentials are never overwritten,
        // including after the owner changes username or password from Settings.
        if (accounts.existsByRole("OWNER")) return;
        if (configuredUsername == null || configuredUsername.isBlank() || configuredPassword == null
            || configuredPassword.isBlank()) {
            throw new IllegalStateException("Set OWNER_USERNAME and OWNER_PASSWORD before creating the first workspace owner.");
        }
        String username = configuredUsername.trim();
        String key = WorkspacePermissions.usernameKey(username);
        if (username.isBlank() || username.length() > 40) throw new IllegalStateException("OWNER_USERNAME must fit the existing 40-character workspace username limit.");
        if (accounts.existsByUsernameKey(key)) {
            throw new IllegalStateException("The configured owner username is already assigned to a staff account.");
        }
        accounts.save(new WorkspaceAccount(username, key, passwordEncoder.encode(configuredPassword),
            "OWNER", true, Instant.now(), java.util.Set.copyOf(WorkspacePermissions.ALL)));
    }
}
