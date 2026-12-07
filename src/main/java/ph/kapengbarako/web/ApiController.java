package ph.kapengbarako.web;

import jakarta.validation.Valid;
import java.util.List;
import java.time.LocalDate;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.transaction.annotation.Transactional;
import ph.kapengbarako.dto.ApiDtos.CreateOrderRequest;
import ph.kapengbarako.dto.ApiDtos.DashboardDto;
import ph.kapengbarako.dto.ApiDtos.OrderDto;
import ph.kapengbarako.dto.ApiDtos.OrderReceiptConfirmationInput;
import ph.kapengbarako.dto.ApiDtos.OrderSubmissionDto;
import ph.kapengbarako.dto.ApiDtos.OrderTrackingDto;
import ph.kapengbarako.dto.ApiDtos.OwnerDto;
import ph.kapengbarako.dto.ApiDtos.PaymentDto;
import ph.kapengbarako.dto.ApiDtos.ProductDto;
import ph.kapengbarako.dto.ApiDtos.ProductInput;
import ph.kapengbarako.dto.ApiDtos.ProfileInput;
import ph.kapengbarako.dto.ApiDtos.OrderStatusInput;
import ph.kapengbarako.dto.ApiDtos.SupplyInput;
import ph.kapengbarako.service.DashboardService;
import ph.kapengbarako.service.FileStorageService;
import ph.kapengbarako.service.OrderService;
import ph.kapengbarako.service.ProductService;
import ph.kapengbarako.service.ProfileService;
import ph.kapengbarako.service.ReceiptService;
import ph.kapengbarako.service.SupplyService;
import ph.kapengbarako.service.ShopSettingsService;
import ph.kapengbarako.dto.ApiDtos.SettingsDto;
import ph.kapengbarako.dto.ApiDtos.SettingsInput;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final ProductService products;
    private final OrderService orders;
    private final ProfileService profiles;
    private final DashboardService dashboard;
    private final ReceiptService receipts;
    private final FileStorageService files;
    private final SupplyService supplies;
    private final ShopSettingsService shopSettings;
    public ApiController(ProductService products, OrderService orders, ProfileService profiles,
                         DashboardService dashboard, ReceiptService receipts, FileStorageService files, SupplyService supplies,
                         ShopSettingsService shopSettings) {
        this.products = products; this.orders = orders; this.profiles = profiles; this.dashboard = dashboard;
        this.receipts = receipts; this.files = files; this.supplies = supplies; this.shopSettings=shopSettings;
    }

    @GetMapping("/products") public List<ProductDto> productList(@RequestParam(defaultValue="false") boolean includeUnavailable) { return products.list(includeUnavailable); }
    @GetMapping("/public/products") public List<ProductDto> publicProductList() { return products.list(false); }
    @GetMapping("/public/business") public ph.kapengbarako.dto.ApiDtos.BusinessDto publicBusiness() { return profiles.business(); }
    @PostMapping("/products") public ProductDto addProduct(@Valid @RequestBody ProductInput input) { return products.create(input); }
    @PutMapping("/products/{id}") public ProductDto editProduct(@PathVariable long id, @Valid @RequestBody ProductInput input) { return products.update(id, input); }
    @Transactional
    @PostMapping(value="/products/with-image", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProductDto addProductWithImage(@Valid @RequestPart("product") ProductInput input, @RequestPart("file") MultipartFile file) {
        return products.create(withImage(input, files.storeImage(file)));
    }
    @Transactional
    @PutMapping(value="/products/{id}/with-image", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProductDto editProductWithImage(@PathVariable long id, @Valid @RequestPart("product") ProductInput input, @RequestPart("file") MultipartFile file) {
        return products.update(id, withImage(input, files.storeImage(file)));
    }
    @DeleteMapping("/products/{id}") public ResponseEntity<Void> deleteProduct(@PathVariable long id) { products.delete(id); return ResponseEntity.noContent().build(); }
    @PostMapping(value="/products/{id}/image", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProductDto productImage(@PathVariable long id, @RequestPart("file") MultipartFile file) { return products.updateImage(id, files.storeImage(file)); }

    private ProductInput withImage(ProductInput input, String imageUrl) {
        return new ProductInput(input.name(), input.category(), input.description(), input.price(), imageUrl,
            input.available(), input.stockQuantity(), input.sizes(), input.sizePrices(), input.reorderLevel());
    }

    @GetMapping("/profile") public OwnerDto profile() { return profiles.get(); }
    @PutMapping("/profile") public OwnerDto editProfile(@Valid @RequestBody ProfileInput input) { return profiles.update(input); }
    @PostMapping(value="/profile/photo", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public OwnerDto profilePhoto(@RequestPart("file") MultipartFile file) { return profiles.updatePhoto(files.storeImage(file)); }
    @GetMapping("/settings") public SettingsDto settings() { return shopSettings.get(); }
    @PutMapping("/settings") public SettingsDto updateSettings(@Valid @RequestBody SettingsInput input) { return shopSettings.update(input); }

    @GetMapping("/dashboard") public DashboardDto dashboard(org.springframework.security.core.Authentication authentication) {
        DashboardDto summary = dashboard.summary();
        boolean canSeeOrders = authentication.getAuthorities().stream().anyMatch(authority ->
            "ROLE_OWNER".equals(authority.getAuthority()) || "PERM_ORDERS".equals(authority.getAuthority()));
        if (canSeeOrders) return summary;
        return new DashboardDto(summary.salesToday(), summary.ordersToday(), summary.totalProducts(), java.util.List.of(),
            java.util.Map.of(), summary.salesOverview(), java.util.List.of(), summary.activeOrders(), summary.pendingOrders(),
            summary.completedOrders(), summary.lowStockProducts(), summary.noStockProducts());
    }
    @GetMapping("/sales-report") public ph.kapengbarako.dto.ApiDtos.SalesReportDto salesReport(@RequestParam LocalDate from, @RequestParam LocalDate to) { return dashboard.report(from, to); }
    @GetMapping("/customers") public List<ph.kapengbarako.dto.ApiDtos.CustomerDto> customers() { return orders.customers(); }
    @GetMapping("/customers/{customerId}") public ph.kapengbarako.dto.ApiDtos.CustomerDetailsDto customerDetails(@PathVariable Long customerId) { return orders.customerDetails(customerId); }
    @GetMapping("/orders") public List<OrderDto> orderList() { return orders.all(); }
    @GetMapping("/order-history") public List<OrderDto> orderHistory() { return orders.completedHistory(); }
    @PostMapping("/public/orders") public OrderSubmissionDto createOrder(@Valid @RequestBody CreateOrderRequest request,
                                                                            @RequestHeader("Idempotency-Key") String requestKey) { return orders.submit(request, requestKey); }
    @GetMapping("/orders/{orderNumber}") public OrderDto getOrder(@PathVariable String orderNumber) { return orders.get(orderNumber); }
    @GetMapping("/public/orders/track/{trackingToken}") public OrderTrackingDto publicOrder(@PathVariable String trackingToken) { return orders.track(trackingToken); }
    @PostMapping("/public/orders/track/{trackingToken}/receipt") public OrderTrackingDto customerReceipt(@PathVariable String trackingToken,
            @Valid @RequestBody OrderReceiptConfirmationInput input) { return orders.confirmCustomerReceipt(trackingToken, input.received()); }
    @PostMapping("/public/orders/track/{trackingToken}/cancel") public ResponseEntity<Void> customerCancelOrder(@PathVariable String trackingToken) { orders.cancelTracked(trackingToken); return ResponseEntity.noContent().build(); }
    @PutMapping("/orders/{orderNumber}/status") public OrderDto updateOrderStatus(@PathVariable String orderNumber, @Valid @RequestBody OrderStatusInput input) { return orders.updateStatus(orderNumber, input.status(), input.reason()); }
    @PostMapping("/orders/{orderNumber}/payment/confirm") public OrderDto confirmCashPayment(@PathVariable String orderNumber) { return orders.confirmCashPayment(orderNumber); }
    @PostMapping("/orders/{orderNumber}/payment/verify") public OrderDto verifyOnlinePayment(@PathVariable String orderNumber) { return orders.verifyOnlinePayment(orderNumber); }
    @DeleteMapping("/orders/{orderNumber}") public ResponseEntity<Void> deleteOrder(@PathVariable String orderNumber) { orders.deleteOrder(orderNumber); return ResponseEntity.noContent().build(); }
    @GetMapping("/payments") public List<PaymentDto> paymentList() { return orders.paymentList(); }
    @GetMapping("/supplies") public List<ph.kapengbarako.dto.ApiDtos.SupplyDto> supplyList() { return supplies.list(); }
    @PostMapping("/supplies") public ph.kapengbarako.dto.ApiDtos.SupplyDto addSupply(@Valid @RequestBody SupplyInput input) { return supplies.create(input); }
    @PutMapping("/supplies/{id}") public ph.kapengbarako.dto.ApiDtos.SupplyDto editSupply(@PathVariable long id, @Valid @RequestBody SupplyInput input) { return supplies.update(id, input); }
    @DeleteMapping("/supplies/{id}") public ResponseEntity<Void> deleteSupply(@PathVariable long id) { supplies.delete(id); return ResponseEntity.noContent().build(); }
    @GetMapping("/public/orders/track/{trackingToken}/receipt")
    public ResponseEntity<byte[]> publicReceipt(@PathVariable String trackingToken, @RequestParam(defaultValue="true") boolean download) {
        return receiptResponse(receipts.createTrackedPdf(trackingToken), "Kapeng-Barako-receipt", download);
    }
    @GetMapping("/orders/{orderNumber}/receipt")
    public ResponseEntity<byte[]> receipt(@PathVariable String orderNumber, @RequestParam(defaultValue="true") boolean download) {
        return receiptResponse(receipts.createPdf(orderNumber), orderNumber, download);
    }
    @GetMapping("/order-history/{orderNumber}/receipt")
    public ResponseEntity<byte[]> completedHistoryReceipt(@PathVariable String orderNumber) {
        OrderDto order = orders.get(orderNumber);
        if (!"COMPLETED".equals(order.status())) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Completed order not found");
        return receiptResponse(receipts.createPdf(orderNumber), orderNumber, true);
    }
    private ResponseEntity<byte[]> receiptResponse(byte[] pdf, String orderNumber, boolean download) {
        String fileName = orderNumber.startsWith("Kapeng-Barako-") ? orderNumber + ".pdf" : "Kapeng-Barako-" + orderNumber + ".pdf";
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION, (download ? ContentDisposition.attachment() : ContentDisposition.inline()).filename(fileName).build().toString())
            .body(pdf);
    }
}
