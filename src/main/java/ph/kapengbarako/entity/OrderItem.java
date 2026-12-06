package ph.kapengbarako.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "order_items")
public class OrderItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false)
    private ShopOrder order;
    @Column(name = "product_id")
    private Long productId;
    @Column(name = "product_name", nullable = false, length = 120)
    private String productName;
    @Column(name = "size_label", nullable = false, length = 40, columnDefinition = "varchar(40) default 'Regular'")
    private String sizeLabel = "Regular";
    @Column(name = "unit_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal unitPrice;
    @Column(nullable = false)
    private int quantity;
    @Column(name = "line_total", nullable = false, precision = 10, scale = 2)
    private BigDecimal lineTotal;

    protected OrderItem() {}
    public OrderItem(Long productId, String productName, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
        this.productId = productId; this.productName = productName; this.unitPrice = unitPrice; this.quantity = quantity; this.lineTotal = lineTotal;
    }
    public OrderItem(Long productId, String productName, String sizeLabel, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {
        this(productId, productName, unitPrice, quantity, lineTotal); this.sizeLabel = sizeLabel == null || sizeLabel.isBlank() ? "Regular" : sizeLabel;
    }
    public void setOrder(ShopOrder order) { this.order = order; }
    public Long getProductId() { return productId; }
    public String getProductName() { return productName; }
    public String getSizeLabel() { return sizeLabel == null || sizeLabel.isBlank() ? "Regular" : sizeLabel; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public int getQuantity() { return quantity; }
    public BigDecimal getLineTotal() { return lineTotal; }
}
