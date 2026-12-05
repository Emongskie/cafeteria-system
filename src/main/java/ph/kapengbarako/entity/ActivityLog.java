package ph.kapengbarako.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "activity_log")
public class ActivityLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, length = 240) private String message;
    @Column(nullable = false) private Instant occurredAt;
    protected ActivityLog() {}
    public ActivityLog(String message, Instant occurredAt) { this.message = message; this.occurredAt = occurredAt; }
    public Long getId() { return id; }
    public String getMessage() { return message; }
    public Instant getOccurredAt() { return occurredAt; }
}
