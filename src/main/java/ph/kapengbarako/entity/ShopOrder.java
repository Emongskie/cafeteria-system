package ph.kapengbarako.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "shop_orders", uniqueConstraints = @UniqueConstraint(name = "uk_order_number", columnNames = "order_number"))
public class ShopOrder {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "order_number", nullable = false, length = 40)
    private String orderNumber;
    @Column(length = 120)
    private String customerName;
    @Column(name = "contact_number", length = 40)
    private String contactNumber;
    @Column(length = 500)
    private String instructions;
    @Column(name = "void_reason", length = 500)
    private String voidReason;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "customer_id")
    private CustomerRecord customer;
    @Column(name = "tracking_token", unique = true, length = 64)
    private String trackingToken;
    @Column(name = "client_request_key", unique = true, length = 80)
    private String clientRequestKey;
    @Column(name = "completed_at")
    private Instant completedAt;
    @Column(name = "customer_received_at")
    private Instant customerReceivedAt;
    @Column(name = "customer_reported_not_received", nullable = false, columnDefinition = "boolean default false")
    private boolean customerReportedNotReceived;
    @Column(nullable = false, length = 24)
    private String status;
    @Column(name = "payment_method", nullable = false, length = 24)
    private String paymentMethod;
    @Column(name = "payment_status", nullable = false, length = 24)
    private String paymentStatus;
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total;
    @Column(name = "amount_received", precision = 10, scale = 2)
    private BigDecimal amountReceived;
    @Column(name = "change_amount", precision = 10, scale = 2)
    private BigDecimal changeAmount;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<OrderItem> items = new ArrayList<>();

    protected ShopOrder() {}
    public ShopOrder(String orderNumber, String customerName, String status, String paymentMethod, String paymentStatus,
                     BigDecimal total, BigDecimal amountReceived, BigDecimal changeAmount, Instant createdAt) {
        this.orderNumber = orderNumber; this.customerName = customerName; this.status = status;
        this.paymentMethod = paymentMethod; this.paymentStatus = paymentStatus; this.total = total;
        this.amountReceived = amountReceived; this.changeAmount = changeAmount; this.createdAt = createdAt;
    }
    public void setCustomerDetails(String contactNumber, String instructions) { this.contactNumber = contactNumber; this.instructions = instructions; }
    public void setCustomer(CustomerRecord customer) { this.customer = customer; }
    public CustomerRecord getCustomer() { return customer; }
    public void setTracking(String trackingToken, String clientRequestKey) { this.trackingToken = trackingToken; this.clientRequestKey = clientRequestKey; }
    public String getTrackingToken() { return trackingToken; }
    public String getClientRequestKey() { return clientRequestKey; }
    public Instant getCompletedAt() { return completedAt; }
    public Instant getCustomerReceivedAt() { return customerReceivedAt; }
    public boolean isCustomerReportedNotReceived() { return customerReportedNotReceived; }
    public void addItem(OrderItem item) { items.add(item); item.setOrder(this); }
    public void markPaid() { paymentStatus = "PAID"; if ("PENDING_PAYMENT".equals(status)) status = "PENDING"; }
    public void markPaymentFailed() { paymentStatus = "FAILED"; }
    public void markRefunded() { paymentStatus = "REFUNDED"; }
    public void updateStatus(String status, String reason) { this.status = status; this.voidReason = reason; }
    public void markCustomerReceipt(boolean received, Instant at) {
        if (received) { status = "COMPLETED"; completedAt = at; customerReceivedAt = at; customerReportedNotReceived = false; }
        else { customerReportedNotReceived = true; customerReceivedAt = at; }
    }
    public void cancelPending() { if ("PENDING_CONFIRMATION".equals(status) || "PENDING_PAYMENT".equals(status)) { status = "CANCELLED"; voidReason = "Customer cancelled before payment was confirmed"; } }
    public Long getId() { return id; }
    public String getOrderNumber() { return orderNumber; }
    public String getCustomerName() { return customerName; }
    public String getContactNumber() { return contactNumber; }
    public String getInstructions() { return instructions; }
    public String getVoidReason() { return voidReason; }
    public String getStatus() { return status; }
    public String getPaymentMethod() { return paymentMethod; }
    public String getPaymentStatus() { return paymentStatus; }
    public BigDecimal getTotal() { return total; }
    public BigDecimal getAmountReceived() { return amountReceived; }
    public BigDecimal getChangeAmount() { return changeAmount; }
    public Instant getCreatedAt() { return createdAt; }
    public List<OrderItem> getItems() { return items; }
}

