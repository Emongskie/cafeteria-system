package ph.kapengbarako.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "customer_records")
public class CustomerRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 120)
    private String name;
    @Column(name = "contact_number", nullable = false, length = 40)
    private String contactNumber;
    @Column(name = "normalized_contact", nullable = false, length = 40)
    private String normalizedContact;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CustomerRecord() {}

    public CustomerRecord(String name, String contactNumber, String normalizedContact) {
        this.name = name;
        this.contactNumber = contactNumber;
        this.normalizedContact = normalizedContact;
    }

    @PrePersist void onCreate() { if (createdAt == null) createdAt = Instant.now(); }
    public Long getId() { return id; }
    public String getName() { return name; }
    public String getContactNumber() { return contactNumber; }
    public String getNormalizedContact() { return normalizedContact; }
    public Instant getCreatedAt() { return createdAt; }
}
