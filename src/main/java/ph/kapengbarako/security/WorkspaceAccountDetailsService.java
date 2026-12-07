package ph.kapengbarako.security;

import java.util.ArrayList;
import java.util.List;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import ph.kapengbarako.entity.WorkspaceAccount;
import ph.kapengbarako.repository.WorkspaceAccountRepository;

@Service
public class WorkspaceAccountDetailsService implements UserDetailsService {
    private final WorkspaceAccountRepository accounts;

    public WorkspaceAccountDetailsService(WorkspaceAccountRepository accounts) { this.accounts = accounts; }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String key = WorkspacePermissions.usernameKey(username);
        WorkspaceAccount account = accounts.findByUsernameKey(key)
            .orElseThrow(() -> new UsernameNotFoundException("Workspace account not found"));
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + account.getRole()));
        var permissions = "OWNER".equals(account.getRole()) ? WorkspacePermissions.ALL : account.getPermissions();
        permissions.forEach(permission -> authorities.add(new SimpleGrantedAuthority("PERM_" + permission)));
        return User.withUsername(account.getUsernameKey())
            .password(account.getPasswordHash())
            .authorities(authorities)
            .disabled(!account.isEnabled())
            .build();
    }
}
