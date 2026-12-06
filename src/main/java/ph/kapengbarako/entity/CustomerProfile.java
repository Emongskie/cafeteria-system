package ph.kapengbarako.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "customer_profiles")
public class CustomerProfile {
    @Id
    @Column(name = "customer_key", length = 40)
    private String customerKey;
    @Column(nullable = false, length = 120)
    private String name;
    @Column(name = "contact_number", nullable = false, length = 40)
    private String contactNumber;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CustomerProfile() {}

    public CustomerProfile(String customerKey, String name, String contactNumber) {
        this.customerKey = customerKey;
        this.name = name;
        this.contactNumber = contactNumber;
    }

    @PrePersist void onCreate() { if (createdAt == null) createdAt = Instant.now(); }
    public String getCustomerKey() { return customerKey; }
    public String getName() { return name; }
    public String getContactNumber() { return contactNumber; }
    public Instant getCreatedAt() { return createdAt; }
}
