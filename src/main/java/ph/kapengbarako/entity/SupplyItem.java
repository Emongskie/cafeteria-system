package ph.kapengbarako.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "supplies")
public class SupplyItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, length = 120) private String name;
    @Column(nullable = false, length = 40) private String unit;
    @Column(nullable = false) private int quantity;
    @Column(name = "reorder_at", nullable = false) private int reorderAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;
    protected SupplyItem() {}
    public SupplyItem(String name, String unit, int quantity, int reorderAt) { this.name=name; this.unit=unit; this.quantity=quantity; this.reorderAt=reorderAt; }
    @PrePersist @PreUpdate void timestamp() { updatedAt=Instant.now(); }
    public Long getId(){return id;} public String getName(){return name;} public String getUnit(){return unit;}
    public int getQuantity(){return quantity;} public int getReorderAt(){return reorderAt;} public Instant getUpdatedAt(){return updatedAt;}
    public void update(String name,String unit,int quantity,int reorderAt){this.name=name;this.unit=unit;this.quantity=quantity;this.reorderAt=reorderAt;}
}
