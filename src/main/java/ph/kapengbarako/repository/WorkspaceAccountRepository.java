package ph.kapengbarako.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import ph.kapengbarako.entity.WorkspaceAccount;

public interface WorkspaceAccountRepository extends JpaRepository<WorkspaceAccount, Long> {
    Optional<WorkspaceAccount> findByUsernameKey(String usernameKey);
    boolean existsByUsernameKey(String usernameKey);
    boolean existsByUsernameKeyAndIdNot(String usernameKey, Long id);
    boolean existsByRole(String role);
    List<WorkspaceAccount> findAllByRoleOrderByCreatedAtAsc(String role);
}
