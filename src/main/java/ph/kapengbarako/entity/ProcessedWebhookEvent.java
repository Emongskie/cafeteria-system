package ph.kapengbarako.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "processed_webhook_events")
public class ProcessedWebhookEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "provider_event_id", nullable = false, unique = true, length = 100) private String providerEventId;
    @Column(nullable = false) private Instant processedAt;
    protected ProcessedWebhookEvent() {}
    public ProcessedWebhookEvent(String providerEventId, Instant processedAt) { this.providerEventId = providerEventId; this.processedAt = processedAt; }
}
