package ph.kapengbarako.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class ApiDtos {
    private ApiDtos() {}
    public record ProductInput(@NotBlank @Size(max=120) String name, @NotBlank @Size(max=80) String category,
                               @Size(max=600) String description, @NotNull @DecimalMin("0.01") BigDecimal price,
                               @Size(max=500) String imageUrl, boolean available, Integer stockQuantity) {}
    public record ProductDto(Long id, String name, String category, String description, BigDecimal price,
                             String imageUrl, boolean available, Integer stockQuantity, Instant updatedAt) {}
    public record OrderLineInput(@NotNull Long productId, @Positive int quantity) {}
    public record CreateOrderRequest(@NotEmpty List<@Valid OrderLineInput> items, @NotBlank String paymentMethod,
                                     BigDecimal amountReceived, @Size(max=120) String customerName) {}
    public record OrderItemDto(Long productId, String name, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {}
    public record OrderDto(Long id, String orderNumber, String customerName, String status, String paymentMethod,
                           String paymentStatus, BigDecimal total, BigDecimal amountReceived, BigDecimal changeAmount,
                           Instant createdAt, String checkoutUrl, List<OrderItemDto> items, boolean demoPayment) {}
    public record PaymentDto(Long id, String orderNumber, String method, String status, BigDecimal amount,
                             String providerSessionId, String providerPaymentId, Instant createdAt, Instant updatedAt,
                             boolean demoPayment) {}
    public record OwnerDto(String name, String tagline, String photoUrl) {}
    public record ProfileInput(@NotBlank @Size(max=120) String name, @NotBlank @Size(max=180) String tagline) {}
    public record ActivityDto(String message, Instant occurredAt) {}
    public record SalesPointDto(String label, BigDecimal total) {}
    public record DashboardDto(BigDecimal salesToday, long ordersToday, long totalProducts,
                               List<OrderDto> recentOrders, Map<String, BigDecimal> paymentBreakdown,
                               List<SalesPointDto> salesOverview, List<ActivityDto> recentActivities) {}
}

