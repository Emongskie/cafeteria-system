package ph.kapengbarako.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import ph.kapengbarako.entity.WorkspaceAccount;

public interface WorkspaceAccountRepository extends JpaRepository<WorkspaceAccount, Long> {
    Optional<WorkspaceAccount> findByUsernameKey(String usernameKey);
    boolean existsByUsernameKey(String usernameKey);
    boolean existsByUsernameKeyAndIdNot(String usernameKey, Long id);
    boolean existsByRole(String role);
    List<WorkspaceAccount> findAllByRoleOrderByCreatedAtAsc(String role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from WorkspaceAccount account where account.passwordRecoveryTokenHash = :hash")
    Optional<WorkspaceAccount> findForPasswordRecovery(@Param("hash") String hash);
}
