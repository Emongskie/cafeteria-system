package ph.kapengbarako.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ApiDtos {
    private ApiDtos() {}
    public record ProductInput(@NotBlank @Size(max=120) String name, @NotBlank @Size(max=80) String category,
                               @Size(max=600) String description, @NotNull @DecimalMin("0.01") BigDecimal price,
                               @Size(max=500) String imageUrl, boolean available, Integer stockQuantity,
                               List<@NotBlank @Size(max=40) String> sizes, Map<String, @DecimalMin("0.01") BigDecimal> sizePrices,
                               @Min(0) Integer reorderLevel) {
        public ProductInput(String name, String category, String description, BigDecimal price, String imageUrl,
                            boolean available, Integer stockQuantity, List<String> sizes, Map<String, BigDecimal> sizePrices) {
            this(name, category, description, price, imageUrl, available, stockQuantity, sizes, sizePrices, null);
        }
    }
    public record ProductDto(Long id, String name, String category, String description, BigDecimal price,
                             String imageUrl, boolean available, Integer stockQuantity, List<String> sizes, Map<String, BigDecimal> sizePrices, Instant updatedAt,
                             int reorderLevel) {}
    public record OrderLineInput(@NotNull Long productId, @Positive int quantity, String size) {}
    public record CreateOrderRequest(@NotEmpty List<@Valid OrderLineInput> items, @NotBlank String paymentMethod,
                                     BigDecimal amountReceived, @NotBlank @Size(max=120) String customerName,
                                     @NotBlank @Size(max=40) String contactNumber, @Size(max=500) String instructions) {}
    public record OrderItemDto(Long productId, String name, String size, BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {}
    public record OrderDto(Long id, String orderNumber, String customerName, String contactNumber, String instructions,
                           String voidReason, String status, String paymentMethod,
                           String paymentStatus, BigDecimal total, BigDecimal amountReceived, BigDecimal changeAmount,
                           Instant createdAt, String checkoutUrl, List<OrderItemDto> items, boolean simulated,
                           Instant completedAt, Instant customerReceivedAt, boolean customerReportedNotReceived) {}
    public record OrderSubmissionDto(String orderNumber, String trackingToken) {}
    public record OrderTrackingDto(String orderNumber, String customerName, Instant createdAt, String status,
                                   String paymentMethod, String paymentStatus, Instant completedAt,
                                   boolean customerReportedNotReceived) {}
    public record OrderReceiptConfirmationInput(boolean received) {}
    public record PaymentDto(Long id, String orderNumber, String method, String status, BigDecimal amount,
                             String providerSessionId, String providerPaymentId, Instant createdAt, Instant updatedAt,
                             boolean simulated) {}
    public record OwnerDto(String name, String tagline, String photoUrl, String location) {}
    public record ProfileInput(@NotBlank @Size(max=120) String name, @NotBlank @Size(max=180) String tagline,
                               @Size(max=220) String location) {}
    public record OrderStatusInput(@NotBlank String status, @Size(max=500) String reason) {}
    public record SupplyInput(@NotBlank @Size(max=120) String name, @NotBlank @Size(max=40) String unit,
                              @Min(0) int quantity, @Min(0) int reorderAt) {}
    public record SupplyDto(Long id, String name, String unit, int quantity, int reorderAt, Instant updatedAt) {}
    public record CustomerDto(Long customerId, String name, String contactNumber, long orderCount, BigDecimal totalSpent,
                              Instant firstOrderAt, Instant lastOrderAt, String latestOrderNumber, List<String> orderNumbers) {}
    public record CustomerDetailsDto(CustomerDto customer, List<OrderDto> orders) {}
    public record BusinessDto(String name, String tagline, String ownerName, String location, String telephone,
                              String mobile, String businessDays, String businessHours) {}
    public record SettingsDto(String shopName, String ownerName, String location, String telephone, String mobile,
                              String businessDays, String businessHours, boolean lowStockNotifications,
                              boolean outOfStockNotifications, boolean newOrderNotifications,
                              boolean paymentNotifications) {}
    public record SettingsInput(@NotBlank @Size(max=120) String shopName, @NotBlank @Size(max=220) String location,
                                @NotBlank @Size(max=40) String telephone, @NotBlank @Size(max=40) String mobile,
                                @NotBlank @Size(max=80) String businessDays, @NotBlank @Size(max=80) String businessHours,
                                boolean lowStockNotifications, boolean outOfStockNotifications,
                                boolean newOrderNotifications, boolean paymentNotifications) {}
    public record SalesReportDto(BigDecimal totalSales, long completedOrders, Map<String, BigDecimal> paymentBreakdown,
                                 Long bestSellerProductId, String bestSellerName, long bestSellerQuantity) {}
    public record ActivityDto(String message, Instant occurredAt) {}
    public record SalesPointDto(String label, BigDecimal total) {}
    public record DashboardDto(BigDecimal salesToday, long ordersToday, long totalProducts,
                               List<OrderDto> recentOrders, Map<String, BigDecimal> paymentBreakdown,
                               List<SalesPointDto> salesOverview, List<ActivityDto> recentActivities,
                               long activeOrders, long pendingOrders, long completedOrders,
                               long lowStockProducts, long noStockProducts) {}
    public record WorkspaceIdentityDto(String username, String fullName, String role, boolean enabled,
                                       boolean recoveryPasscodeConfigured, Instant createdAt, Set<String> permissions) {}
    public record WorkspaceAccountDto(Long id, String fullName, String username, String role, boolean enabled, Instant createdAt,
                                      List<String> permissions) {}
    public record CreateStaffAccountInput(@NotBlank @Size(max=120) String fullName,
                                          @NotBlank @Size(max=40) String username,
                                          @NotBlank @Size(max=72) String password,
                                          @NotBlank @Size(max=72) String confirmPassword,
                                          @NotBlank String recoveryPasscode,
                                          @NotBlank String confirmRecoveryPasscode) {}
    public record RecoverStaffUsernameInput(@NotBlank @Size(max=120) String fullName,
                                             @NotBlank String recoveryPasscode) {}
    public record VerifyStaffRecoveryInput(@NotBlank @Size(max=40) String username,
                                            @NotBlank String recoveryPasscode) {}
    public record ResetStaffPasswordInput(@NotBlank String recoveryToken,
                                           @NotBlank @Size(max=72) String password,
                                           @NotBlank @Size(max=72) String confirmPassword) {}
    public record SetStaffRecoveryPasscodeInput(@NotBlank String currentPassword,
                                                 @NotBlank String recoveryPasscode,
                                                 @NotBlank String confirmRecoveryPasscode) {}
    public record WorkspaceAccountStatusInput(boolean enabled) {}
    public record WorkspacePermissionsInput(Set<@NotBlank String> permissions) {}
    public record ChangeUsernameInput(@NotBlank String currentPassword,
                                      @NotBlank @Size(max=40) String newUsername) {}
    public record ChangePasswordInput(@NotBlank String currentPassword,
                                      @NotBlank @Size(max=72) String newPassword,
                                      @NotBlank @Size(max=72) String confirmPassword) {}
}
