package ph.kapengbarako.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import ph.kapengbarako.entity.CustomerProfile;

public interface CustomerRepository extends JpaRepository<CustomerProfile, String> {
    List<CustomerProfile> findAllByOrderByCreatedAtDesc();
}
