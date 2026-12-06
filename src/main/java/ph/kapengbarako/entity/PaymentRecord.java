package ph.kapengbarako.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payments")
public class PaymentRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private ShopOrder order;
    @Column(nullable = false, length = 24)
    private String method;
    @Column(nullable = false, length = 24)
    private String status;
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;
    @Column(name = "provider_session_id", length = 100)
    private String providerSessionId;
    @Column(name = "provider_payment_id", length = 100)
    private String providerPaymentId;
    @Column(name = "checkout_url", length = 1000)
    private String checkoutUrl;
    @Column(name = "demo_payment", nullable = false, columnDefinition = "boolean default false")
    private boolean demoPayment;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentRecord() {}
    public PaymentRecord(ShopOrder order, String method, String status, BigDecimal amount, Instant now) {
        this.order = order; this.method = method; this.status = status; this.amount = amount; this.createdAt = now; this.updatedAt = now;
    }
    public void setCheckout(String sessionId, String url, Instant now) { providerSessionId = sessionId; checkoutUrl = url; updatedAt = now; }
    public void markPaid(String paymentId, Instant now) { status = "PAID"; providerPaymentId = paymentId; updatedAt = now; }
    public void markFailed(String paymentId, Instant now) { if (!"PAID".equals(status)) { status = "FAILED"; providerPaymentId = paymentId; updatedAt = now; } }
    public void markRefunded(Instant now) { status = "REFUNDED"; updatedAt = now; }
    public void markCashPaid(Instant now) { status = "PAID"; updatedAt = now; }
    public void cancelPending(Instant now) { if ("PENDING".equals(status)) { status = "CANCELLED"; updatedAt = now; } }
    public Long getId() { return id; }
    public ShopOrder getOrder() { return order; }
    public String getMethod() { return method; }
    public String getStatus() { return status; }
    public BigDecimal getAmount() { return amount; }
    public String getProviderSessionId() { return providerSessionId; }
    public String getProviderPaymentId() { return providerPaymentId; }
    public String getCheckoutUrl() { return checkoutUrl; }
    public boolean isDemoPayment() { return demoPayment; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
