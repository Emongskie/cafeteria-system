package ph.kapengbarako.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import ph.kapengbarako.entity.CustomerRecord;

public interface CustomerRecordRepository extends JpaRepository<CustomerRecord, Long> {
    List<CustomerRecord> findAllByNameIgnoreCaseAndNormalizedContactOrderByCreatedAtAsc(String name, String normalizedContact);
    List<CustomerRecord> findAllByOrderByCreatedAtDesc();
}
