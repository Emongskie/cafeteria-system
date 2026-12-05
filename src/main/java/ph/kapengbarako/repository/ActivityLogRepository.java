package ph.kapengbarako.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import ph.kapengbarako.entity.ActivityLog;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {
    List<ActivityLog> findTop10ByOrderByOccurredAtDesc();
}
