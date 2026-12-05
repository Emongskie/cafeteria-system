package ph.kapengbarako.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ph.kapengbarako.entity.ProcessedWebhookEvent;

public interface ProcessedWebhookRepository extends JpaRepository<ProcessedWebhookEvent, Long> {
    boolean existsByProviderEventId(String providerEventId);
}
