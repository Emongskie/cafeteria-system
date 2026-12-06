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
                               @Size(max=500) String imageUrl, boolean available, Integer stockQuantity,
                               List<@NotBlank @Size(max=40) String> sizes, Map<String, @DecimalMin("0.01") BigDecimal> sizePrices) {}
    public record ProductDto(Long id, String name, String category, String description, BigDecimal price,
                             String imageUrl, boolean available, Integer stockQuantity, List<String> sizes, Map<String, BigDecimal> sizePrices, Instant updatedAt) {}
    public record OrderLineInput(@NotNull Long productId, @Positive int quantity, String size) {}
    public record CreateOrderRequest(@NotEmpty List<@Valid OrderLineInput> items, @NotBlank String paymentMethod,
                                     BigDecimal amountReceived, @NotBlank @Size(max=120) String customerName,
                                     @NotBlank @Size(max=40) String contactNumber, @Size(max=500) String instructions) {}
    public record OrderItemDto(Long productId, String name, String size, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {}
    public record OrderDto(Long id, String orderNumber, String customerName, String contactNumber, String instructions,
                           String voidReason, String status, String paymentMethod,
                           String paymentStatus, BigDecimal total, BigDecimal amountReceived, BigDecimal changeAmount,
                           Instant createdAt, String checkoutUrl, List<OrderItemDto> items, boolean simulated) {}
    public record PaymentDto(Long id, String orderNumber, String method, String status, BigDecimal amount,
                             String providerSessionId, String providerPaymentId, Instant createdAt, Instant updatedAt,
                             boolean simulated) {}
    public record OwnerDto(String name, String tagline, String photoUrl, String location) {}
    public record ProfileInput(@NotBlank @Size(max=120) String name, @NotBlank @Size(max=180) String tagline,
                               @Size(max=220) String location) {}
    public record OrderStatusInput(@NotBlank String status, @Size(max=500) String reason) {}
    public record SupplyInput(@NotBlank @Size(max=120) String name, @NotBlank @Size(max=40) String unit,
                              @Positive int quantity, @Positive int reorderAt) {}
    public record SupplyDto(Long id, String name, String unit, int quantity, int reorderAt, Instant updatedAt) {}
    public record CustomerDto(String customerId, String name, String contactNumber, long orderCount, BigDecimal totalSpent, Instant firstOrderAt, Instant lastOrderAt) {}
    public record CustomerDetailsDto(CustomerDto customer, List<OrderDto> orders) {}
    public record BusinessDto(String name, String tagline, String location) {}
    public record SalesReportDto(BigDecimal totalSales, long completedOrders, Map<String, BigDecimal> paymentBreakdown) {}
    public record ActivityDto(String message, Instant occurredAt) {}
    public record SalesPointDto(String label, BigDecimal total) {}
    public record DashboardDto(BigDecimal salesToday, long ordersToday, long totalProducts,
                               List<OrderDto> recentOrders, Map<String, BigDecimal> paymentBreakdown,
                               List<SalesPointDto> salesOverview, List<ActivityDto> recentActivities) {}
}
