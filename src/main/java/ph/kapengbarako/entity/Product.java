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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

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
    @Column(name = "size_prices", length = 500, columnDefinition = "varchar(500) default ''")
    private String sizePrices = "";
    @Column(nullable = false)
    private boolean available = true;
    private Integer stockQuantity;
    @Column(name = "reorder_level", nullable = false, columnDefinition = "integer default 5")
    private int reorderLevel = 5;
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
    public int getReorderLevel() { return reorderLevel; }
    public java.util.List<String> getSizes() {
        var configured = java.util.Arrays.stream((sizeOptions == null ? "Regular" : sizeOptions).split(",")).map(String::trim).filter(s -> !s.isBlank()).toList();
        if (isSizedDrink()) return java.util.List.of("Small", "Medium", "Large");
        return configured;
    }
    public Map<String, BigDecimal> getSizePrices() {
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        if (sizePrices == null || sizePrices.isBlank()) return result;
        for (String entry : sizePrices.split("\\|")) {
            int split = entry.lastIndexOf('=');
            if (split <= 0) continue;
            try { result.put(entry.substring(0, split), new BigDecimal(entry.substring(split + 1))); }
            catch (NumberFormatException ignored) { /* Ignore malformed legacy values and use the base price. */ }
        }
        return result;
    }
    public BigDecimal getPriceForSize(String size) { return getSizePrices().getOrDefault(size, price); }
    public boolean requiresSizeChoice() { return getSizes().size() > 1; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    private boolean isSizedDrink() { return category != null && (category.equalsIgnoreCase("Coffee") || category.equalsIgnoreCase("Tea")); }
    public void update(String name, String category, String description, BigDecimal price, String imageUrl, boolean available, Integer stockQuantity) {
        this.name = name; this.category = category; this.description = description == null ? "" : description;
        this.price = price; this.imageUrl = imageUrl; this.available = available; this.stockQuantity = stockQuantity;
    }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public void setReorderLevel(int reorderLevel) { this.reorderLevel = Math.max(0, reorderLevel); }
    public void setSizes(java.util.List<String> sizes) { this.sizeOptions = sizes == null || sizes.isEmpty() ? "Regular" : sizes.stream().map(String::trim).filter(s -> !s.isBlank()).distinct().collect(java.util.stream.Collectors.joining(",")); }
    public void setSizePrices(Map<String, BigDecimal> prices) {
        this.sizePrices = prices == null ? "" : prices.entrySet().stream().filter(entry -> entry.getKey() != null && entry.getValue() != null)
            .map(entry -> entry.getKey().trim() + "=" + entry.getValue().toPlainString()).collect(Collectors.joining("|"));
    }
}
