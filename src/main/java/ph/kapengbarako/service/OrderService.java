package ph.kapengbarako.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ph.kapengbarako.dto.ApiDtos.CreateOrderRequest;
import ph.kapengbarako.dto.ApiDtos.OrderDto;
import ph.kapengbarako.dto.ApiDtos.OrderItemDto;
import ph.kapengbarako.dto.ApiDtos.OrderSubmissionDto;
import ph.kapengbarako.dto.ApiDtos.OrderTrackingDto;
import ph.kapengbarako.dto.ApiDtos.PaymentDto;
import ph.kapengbarako.entity.ActivityLog;
import ph.kapengbarako.entity.CustomerRecord;
import ph.kapengbarako.entity.OrderItem;
import ph.kapengbarako.entity.PaymentRecord;
import ph.kapengbarako.entity.Product;
import ph.kapengbarako.entity.ShopOrder;
import ph.kapengbarako.repository.ActivityLogRepository;
import ph.kapengbarako.repository.CustomerRecordRepository;
import ph.kapengbarako.repository.OrderRepository;
import ph.kapengbarako.repository.PaymentRepository;
import ph.kapengbarako.repository.ProductRepository;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final ProductRepository products;
    private final PaymentRepository payments;
    private final ActivityLogRepository activity;
    private final Clock clock;
    private final CustomerRecordRepository customers;

    public OrderService(OrderRepository orders, ProductRepository products, PaymentRepository payments,
                        ActivityLogRepository activity, Clock clock,
                        CustomerRecordRepository customers) {
        this.orders = orders; this.products = products; this.payments = payments; this.activity = activity;
        this.clock = clock; this.customers = customers;
    }

    @Transactional
    public OrderDto create(CreateOrderRequest request) {
        return createOrder(request, UUID.randomUUID().toString());
    }

    @Transactional
    public OrderSubmissionDto submit(CreateOrderRequest request, String requestKey) {
        if (requestKey == null || requestKey.isBlank() || requestKey.length() > 80)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Order request key is missing. Please try again.");
        ShopOrder previous = orders.findByClientRequestKey(requestKey).orElse(null);
        if (previous != null) return new OrderSubmissionDto(previous.getOrderNumber(), previous.getTrackingToken());
        OrderDto created = createOrder(request, requestKey);
        ShopOrder saved = orders.findByOrderNumber(created.orderNumber()).orElseThrow();
        return new OrderSubmissionDto(saved.getOrderNumber(), saved.getTrackingToken());
    }

    private OrderDto createOrder(CreateOrderRequest request, String requestKey) {
        String method = request.paymentMethod().trim().toUpperCase(Locale.ROOT);
        if (!List.of("GCASH", "MAYA", "CARD", "CASH").contains(method))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose GCash, Maya, card, or cash");
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        List<OrderItem> lineItems = new ArrayList<>();
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (var line : request.items()) quantities.merge(line.productId(), line.quantity(), Integer::sum);
        for (var line : request.items()) {
            Product product = products.findById(line.productId()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "A selected product no longer exists"));
            int quantity = line.quantity();
            if (!product.isAvailable()) throw new ResponseStatusException(HttpStatus.CONFLICT, product.getName() + " is unavailable");
            if (product.getStockQuantity() != null && product.getStockQuantity() < quantities.get(line.productId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Not enough stock for " + product.getName());
            }
            if (product.requiresSizeChoice() && (line.size() == null || line.size().isBlank()))
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a size for " + product.getName());
            String size = line.size() == null || line.size().isBlank() ? "Regular" : line.size().trim();
            if (!product.getSizes().contains(size)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose an available size for " + product.getName());
            BigDecimal unitPrice = product.getPriceForSize(size);
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2);
            total = total.add(lineTotal);
            lineItems.add(new OrderItem(product.getId(), product.getName(), size, unitPrice, quantity, lineTotal));
        }
        Instant now = Instant.now(clock);
        String orderNumber = "KB-" + Long.toString(now.toEpochMilli(), 36).toUpperCase(Locale.ROOT) + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        String initialPaymentStatus = "CASH".equals(method) ? "PENDING_PAYMENT" : "PENDING";
        ShopOrder order = new ShopOrder(orderNumber, cleanName(request.customerName()), "PENDING_CONFIRMATION",
            method, initialPaymentStatus, total, null, BigDecimal.ZERO.setScale(2), now);
        String contact = request.contactNumber().trim();
        order.setCustomerDetails(contact, cleanName(request.instructions()));
        String name = order.getCustomerName() == null ? "Customer" : order.getCustomerName();
        String normalizedContact = customerKey(contact);
        CustomerRecord profile = customers.findAllByNameIgnoreCaseAndNormalizedContactOrderByCreatedAtAsc(name, normalizedContact)
            .stream().findFirst().orElseGet(() -> customers.save(new CustomerRecord(name, contact, normalizedContact)));
        order.setCustomer(profile);
        order.setTracking(newTrackingToken(), requestKey);
        lineItems.forEach(order::addItem);
        orders.saveAndFlush(order);
        PaymentRecord payment = new PaymentRecord(order, method, "CASH".equals(method) ? "PENDING_PAYMENT" : "PENDING", total, now);
        payments.save(payment);
        activity.save(new ActivityLog("Order awaiting owner confirmation: " + orderNumber, now));
        return dto(order, payment);
    }

    @Transactional(readOnly = true)
    public List<OrderDto> list() {
        return all();
    }

    @Transactional(readOnly = true)
    public OrderDto get(String orderNumber) {
        ShopOrder order = orders.findByOrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        return dto(order, payments.findByOrder_OrderNumber(orderNumber).orElse(null));
    }

    @Transactional(readOnly = true)
    public OrderTrackingDto track(String trackingToken) { return trackingDto(findTracked(trackingToken)); }

    @Transactional
    public OrderTrackingDto confirmCustomerReceipt(String trackingToken, boolean received) {
        ShopOrder order = findTracked(trackingToken);
        if ("COMPLETED".equals(order.getStatus())) return trackingDto(order);
        if (!"READY_TO_SERVE".equals(order.getStatus()) && !"READY".equals(order.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The owner has not marked this order Ready to Serve yet");
        Instant now = Instant.now(clock);
        order.markCustomerReceipt(received, now);
        activity.save(new ActivityLog(received ? "Customer confirmed receipt of order: " + order.getOrderNumber()
            : "Customer reported order not received: " + order.getOrderNumber(), now));
        return trackingDto(order);
    }

    @Transactional
    public void cancelTracked(String trackingToken) {
        ShopOrder order = findTracked(trackingToken);
        if (!"PENDING_CONFIRMATION".equals(order.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Only an order awaiting confirmation can be cancelled");
        order.cancelPending();
        activity.save(new ActivityLog("Customer cancelled order: " + order.getOrderNumber(), Instant.now(clock)));
    }

    private ShopOrder findTracked(String trackingToken) {
        if (trackingToken == null || trackingToken.length() < 40)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Order tracking link is invalid");
        return orders.findByTrackingToken(trackingToken)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order tracking link is invalid"));
    }

    private static String newTrackingToken() {
        byte[] bytes = new byte[32];
        new java.security.SecureRandom().nextBytes(bytes);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @Transactional
    public void cancel(String orderNumber) {
        ShopOrder order = orders.findByOrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!("PENDING_CONFIRMATION".equals(order.getStatus()) || "PENDING_PAYMENT".equals(order.getStatus()))) throw new ResponseStatusException(HttpStatus.CONFLICT, "Only unconfirmed orders can be cancelled; completed transactions are retained for receipts and reports");
        order.cancelPending();
        activity.save(new ActivityLog("Cancelled unpaid order: " + orderNumber, Instant.now(clock)));
    }

    @Transactional
    public OrderDto updateStatus(String orderNumber, String requestedStatus, String reason) {
        ShopOrder order = orders.findByOrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        String next = requestedStatus == null ? "" : requestedStatus.trim().toUpperCase(Locale.ROOT);
        if (!List.of("CONFIRMED", "PREPARING", "READY_TO_SERVE", "READY", "CANCELLED").contains(next))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid order status");
        if ("COMPLETED".equals(order.getStatus()) || "CANCELLED".equals(order.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is already closed");
        if ("CANCELLED".equals(next) && (reason == null || reason.isBlank()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Add a reason before cancelling this order");
        boolean allowed = switch (next) {
            case "CONFIRMED" -> "PENDING_CONFIRMATION".equals(order.getStatus()) || "PENDING".equals(order.getStatus()) || "PENDING_PAYMENT".equals(order.getStatus());
            case "PREPARING" -> "CONFIRMED".equals(order.getStatus());
            case "READY_TO_SERVE" -> "PREPARING".equals(order.getStatus());
            case "READY" -> "PREPARING".equals(order.getStatus());
            case "CANCELLED" -> true;
            default -> false;
        };
        if (!allowed) throw new ResponseStatusException(HttpStatus.CONFLICT, "Move the order through the next step in its workflow");
        boolean approvingNewOrder = "CONFIRMED".equals(next) && "PENDING_CONFIRMATION".equals(order.getStatus());
        if (approvingNewOrder) validateStockForConfirmation(order);
        order.updateStatus(next, "CANCELLED".equals(next) ? reason.trim() : null);
        if (approvingNewOrder) reduceStock(order);
        activity.save(new ActivityLog(("CANCELLED".equals(next) ? "Cancelled order: " : "Order " + next.toLowerCase(Locale.ROOT) + ": ") + orderNumber, Instant.now(clock)));
        return dto(order, payments.findByOrder_OrderNumber(orderNumber).orElse(null));
    }

    @Transactional
    public OrderDto confirmCashPayment(String orderNumber) {
        ShopOrder order = orders.findByOrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!"CASH".equals(order.getPaymentMethod())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Only cash orders can be confirmed here");
        if (!"PENDING_PAYMENT".equals(order.getPaymentStatus()) || "CANCELLED".equals(order.getStatus()))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This cash payment is no longer awaiting confirmation");
        PaymentRecord payment = payments.findByOrder_OrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment record not found"));
        if (!"PENDING_PAYMENT".equals(payment.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "This cash payment is no longer pending");
        Instant now = Instant.now(clock);
        payment.markCashPaid(now);
        order.markPaid();
        activity.save(new ActivityLog("Cash payment confirmed by owner: " + orderNumber, now));
        return dto(order, payment);
    }

    @Transactional
    public OrderDto verifyOnlinePayment(String orderNumber) {
        ShopOrder order = orders.findByOrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if ("CASH".equals(order.getPaymentMethod())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Cash payments must be confirmed after cash is received");
        if ("CANCELLED".equals(order.getStatus()) || "COMPLETED".equals(order.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "This order is already closed");
        PaymentRecord payment = payments.findByOrder_OrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Payment record not found"));
        if (!"PENDING".equals(payment.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "This payment is no longer awaiting verification");
        Instant now = Instant.now(clock);
        payment.markOwnerVerified(now);
        order.markPaid();
        activity.save(new ActivityLog("Owner verified payment for order: " + orderNumber, now));
        return dto(order, payment);
    }

    @Transactional(readOnly = true)
    public List<OrderDto> recent(int count) {
        return orders.findTop20ByOrderByCreatedAtDesc().stream().limit(Math.max(1, Math.min(20, count)))
            .map(order -> dto(order, payments.findByOrder_OrderNumber(order.getOrderNumber()).orElse(null))).toList();
    }

    @Transactional
    public void confirmProviderPayment(String orderNumber, String sessionId, String providerPaymentId) {
        ShopOrder order = orders.findByOrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found for payment reference"));
        PaymentRecord payment = payments.findByProviderSessionId(sessionId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Checkout session is not associated with this order"));
        if (!payment.getOrder().getId().equals(order.getId())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Payment reference does not match order");
        if (!"PAID".equals(payment.getStatus())) {
            payment.markPaid(providerPaymentId, Instant.now(clock));
            order.markPaid();
            activity.save(new ActivityLog("Online payment confirmed: " + orderNumber, Instant.now(clock)));
        }
    }

    @Transactional
    public void failProviderPayment(String paymentId) {
        payments.findByProviderPaymentId(paymentId).ifPresent(payment -> {
            payment.markFailed(paymentId, Instant.now(clock));
            activity.save(new ActivityLog("Payment failed for order: " + payment.getOrder().getOrderNumber(), Instant.now(clock)));
        });
    }

    @Transactional
    public void failProviderPayment(String orderNumber, String paymentId) {
        payments.findByOrder_OrderNumber(orderNumber).ifPresent(payment -> {
            payment.markFailed(paymentId, Instant.now(clock));
            activity.save(new ActivityLog("Payment failed for order: " + orderNumber, Instant.now(clock)));
        });
    }

    @Transactional
    public void refundProviderPayment(String paymentId) {
        payments.findByProviderPaymentId(paymentId).ifPresent(payment -> {
            payment.markRefunded(Instant.now(clock));
            payment.getOrder().markRefunded();
            activity.save(new ActivityLog("Payment refunded for order: " + payment.getOrder().getOrderNumber(), Instant.now(clock)));
        });
    }

    @Transactional(readOnly = true)
    public List<OrderDto> between(Instant from, Instant to) {
        return orders.findByCreatedAtBetweenOrderByCreatedAtAsc(from, to).stream()
            .map(order -> dto(order, payments.findByOrder_OrderNumber(order.getOrderNumber()).orElse(null))).toList();
    }

    @Transactional(readOnly = true)
    public List<OrderDto> all() {
        return orders.findAllByOrderByCreatedAtDesc().stream().map(order -> dto(order, payments.findByOrder_OrderNumber(order.getOrderNumber()).orElse(null))).toList();
    }

    @Transactional(readOnly = true)
    public List<OrderDto> completedHistory() {
        return orders.findAllByOrderByCreatedAtDesc().stream().filter(order -> "COMPLETED".equals(order.getStatus()))
            .map(order -> dto(order, payments.findByOrder_OrderNumber(order.getOrderNumber()).orElse(null))).toList();
    }

    @Transactional
    public void deleteOrder(String orderNumber) {
        ShopOrder order = orders.findByOrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        payments.findByOrder_OrderNumber(orderNumber).ifPresent(payments::delete);
        orders.delete(order);
        activity.save(new ActivityLog("Deleted order and its associated receipt/payment record: " + orderNumber, Instant.now(clock)));
    }

    @Transactional
    public List<ph.kapengbarako.dto.ApiDtos.CustomerDto> customers() {
        List<ShopOrder> allOrders = orders.findAllByOrderByCreatedAtDesc();
        Map<Long, List<ShopOrder>> grouped = new LinkedHashMap<>();
        for (ShopOrder order : allOrders) {
            if (order.getCustomer() != null) grouped.computeIfAbsent(order.getCustomer().getId(), ignored -> new ArrayList<>()).add(order);
        }
        return customers.findAllByOrderByCreatedAtDesc().stream()
            .map(profile -> customerSummary(profile, grouped.getOrDefault(profile.getId(), List.of())))
            .toList();
    }

    @Transactional
    public ph.kapengbarako.dto.ApiDtos.CustomerDetailsDto customerDetails(Long customerId) {
        CustomerRecord profile = customers.findById(customerId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Customer not found"));
        List<ShopOrder> rows = orders.findAllByCustomer_IdOrderByCreatedAtDesc(customerId);
        var details = rows.stream().map(order -> dto(order, payments.findByOrder_OrderNumber(order.getOrderNumber()).orElse(null))).toList();
        return new ph.kapengbarako.dto.ApiDtos.CustomerDetailsDto(customerSummary(profile, rows), details);
    }

    private ph.kapengbarako.dto.ApiDtos.CustomerDto customerSummary(CustomerRecord profile, List<ShopOrder> rows) {
        BigDecimal spent = rows.stream().filter(order -> "PAID".equals(order.getPaymentStatus()) && !"REFUNDED".equals(order.getPaymentStatus()))
            .map(ShopOrder::getTotal).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
        List<String> orderNumbers = rows.stream().map(ShopOrder::getOrderNumber).toList();
        Instant first = rows.isEmpty() ? null : rows.get(rows.size() - 1).getCreatedAt();
        Instant last = rows.isEmpty() ? null : rows.get(0).getCreatedAt();
        String latest = orderNumbers.isEmpty() ? null : orderNumbers.get(0);
        return new ph.kapengbarako.dto.ApiDtos.CustomerDto(profile.getId(), profile.getName(), profile.getContactNumber(),
            rows.size(), spent, first, last, latest, orderNumbers);
    }

    public static String customerKey(String contactNumber) {
        if (contactNumber == null) return "";
        String digits = contactNumber.replaceAll("\\D", "");
        if (digits.startsWith("63") && digits.length() == 12) return "0" + digits.substring(2);
        return digits;
    }

    @Transactional(readOnly = true)
    public List<PaymentDto> paymentList() {
        return payments.findTop50ByOrderByCreatedAtDesc().stream().map(p -> new PaymentDto(p.getId(), p.getOrder().getOrderNumber(), p.getMethod(), p.getStatus(), p.getAmount(), p.getProviderSessionId(), p.getProviderPaymentId(), p.getCreatedAt(), p.getUpdatedAt(), p.isSimulated())).toList();
    }

    private void validateStockForConfirmation(ShopOrder order) {
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (OrderItem item : order.getItems()) if (item.getProductId() != null) quantities.merge(item.getProductId(), item.getQuantity(), Integer::sum);
        for (var entry : quantities.entrySet()) {
            Product product = products.findById(entry.getKey()).orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "A product in this order is no longer available"));
            if (!product.isAvailable() || (product.getStockQuantity() != null && product.getStockQuantity() < entry.getValue()))
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Not enough stock to confirm " + product.getName());
        }
    }

    private void reduceStock(ShopOrder order) {
        for (OrderItem item : order.getItems()) {
            if (item.getProductId() == null) continue;
            products.findById(item.getProductId()).ifPresent(product -> {
                if (product.getStockQuantity() != null) product.update(product.getName(), product.getCategory(), product.getDescription(),
                    product.getPrice(), product.getImageUrl(), product.isAvailable(), Math.max(0, product.getStockQuantity() - item.getQuantity()));
            });
        }
    }

    private static String cleanName(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    public static OrderDto dto(ShopOrder order, PaymentRecord payment) {
        List<OrderItemDto> items = order.getItems().stream().map(item -> new OrderItemDto(item.getProductId(), item.getProductName(), item.getSizeLabel(), item.getUnitPrice(), item.getQuantity(), item.getLineTotal())).toList();
        return new OrderDto(order.getId(), order.getOrderNumber(), order.getCustomerName(), order.getContactNumber(), order.getInstructions(), order.getVoidReason(), order.getStatus(), order.getPaymentMethod(),
            order.getPaymentStatus(), order.getTotal(), order.getAmountReceived(), order.getChangeAmount(), order.getCreatedAt(),
            payment == null ? null : payment.getCheckoutUrl(), items, payment != null && payment.isSimulated(),
            order.getCompletedAt(), order.getCustomerReceivedAt(), order.isCustomerReportedNotReceived());
    }

    private static OrderTrackingDto trackingDto(ShopOrder order) {
        return new OrderTrackingDto(order.getOrderNumber(), order.getCustomerName(), order.getCreatedAt(), order.getStatus(),
            order.getPaymentMethod(), order.getPaymentStatus(), order.getCompletedAt(), order.isCustomerReportedNotReceived());
    }
}
