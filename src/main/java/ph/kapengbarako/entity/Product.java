package ph.kapengbarako.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "products")
public class Product {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 120)
    private String name;
    @Column(nullable = false, length = 80)
    private String category;
    @Column(nullable = false, length = 600)
    private String description = "";
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;
    @Column(length = 500)
    private String imageUrl;
    @Column(name = "size_options", length = 300, columnDefinition = "varchar(300) default 'Regular'")
    private String sizeOptions = "Regular";
    @Column(nullable = false)
    private boolean available = true;
    private Integer stockQuantity;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    protected Product() {}

    public Product(String name, String category, String description, BigDecimal price, String imageUrl, boolean available, Integer stockQuantity) {
        this.name = name; this.category = category; this.description = description == null ? "" : description;
        this.price = price; this.imageUrl = imageUrl; this.available = available; this.stockQuantity = stockQuantity;
    }

    @PrePersist void onCreate() { createdAt = Instant.now(); updatedAt = createdAt; }
    @PreUpdate void onUpdate() { updatedAt = Instant.now(); }
    public Long getId() { return id; }
    public String getName() { return name; }
    public String getCategory() { return category; }
    public String getDescription() { return description; }
    public BigDecimal getPrice() { return price; }
    public String getImageUrl() { return imageUrl; }
    public boolean isAvailable() { return available; }
    public Integer getStockQuantity() { return stockQuantity; }
    public java.util.List<String> getSizes() { return java.util.Arrays.stream((sizeOptions == null ? "Regular" : sizeOptions).split(",")).map(String::trim).filter(s -> !s.isBlank()).toList(); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void update(String name, String category, String description, BigDecimal price, String imageUrl, boolean available, Integer stockQuantity) {
        this.name = name; this.category = category; this.description = description == null ? "" : description;
        this.price = price; this.imageUrl = imageUrl; this.available = available; this.stockQuantity = stockQuantity;
    }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public void setSizes(java.util.List<String> sizes) { this.sizeOptions = sizes == null || sizes.isEmpty() ? "Regular" : sizes.stream().map(String::trim).filter(s -> !s.isBlank()).distinct().collect(java.util.stream.Collectors.joining(",")); }
}
