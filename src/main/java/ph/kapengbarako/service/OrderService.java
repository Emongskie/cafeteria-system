package ph.kapengbarako.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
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
import ph.kapengbarako.dto.ApiDtos.PaymentDto;
import ph.kapengbarako.entity.ActivityLog;
import ph.kapengbarako.entity.OrderItem;
import ph.kapengbarako.entity.PaymentRecord;
import ph.kapengbarako.entity.Product;
import ph.kapengbarako.entity.ShopOrder;
import ph.kapengbarako.repository.ActivityLogRepository;
import ph.kapengbarako.repository.OrderRepository;
import ph.kapengbarako.repository.PaymentRepository;
import ph.kapengbarako.repository.ProductRepository;

@Service
public class OrderService {
    private final OrderRepository orders;
    private final ProductRepository products;
    private final PaymentRepository payments;
    private final ActivityLogRepository activity;
    private final PayMongoService payMongo;
    private final Clock clock;

    public OrderService(OrderRepository orders, ProductRepository products, PaymentRepository payments,
                        ActivityLogRepository activity, PayMongoService payMongo, Clock clock) {
        this.orders = orders; this.products = products; this.payments = payments; this.activity = activity;
        this.payMongo = payMongo; this.clock = clock;
    }

    @Transactional
    public OrderDto create(CreateOrderRequest request) {
        return createOrder(request, false);
    }

    @Transactional
    public OrderDto createDemo(CreateOrderRequest request) {
        return createOrder(request, true);
    }

    private OrderDto createOrder(CreateOrderRequest request, boolean forceDemoPayment) {
        String method = request.paymentMethod().trim().toUpperCase(Locale.ROOT);
        if (!List.of("CASH", "GCASH", "MAYA", "CARD").contains(method)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose Cash, GCash, Maya, or Card");
        }
        boolean demoPayment = !method.equals("CASH") && (forceDemoPayment || payMongo.demoMode());
        if (!method.equals("CASH") && !demoPayment && !payMongo.configured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                "Online checkout is not configured. Set PAYMONGO_SECRET_KEY and PAYMONGO_WEBHOOK_SECRET.");
        }
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        List<OrderItem> lineItems = new ArrayList<>();
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (var line : request.items()) quantities.merge(line.productId(), line.quantity(), Integer::sum);
        for (var entry : quantities.entrySet()) {
            Product product = products.findById(entry.getKey()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "A selected product no longer exists"));
            int quantity = entry.getValue();
            if (!product.isAvailable()) throw new ResponseStatusException(HttpStatus.CONFLICT, product.getName() + " is unavailable");
            if (product.getStockQuantity() != null && product.getStockQuantity() < quantity) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Not enough stock for " + product.getName());
            }
            BigDecimal lineTotal = product.getPrice().multiply(BigDecimal.valueOf(quantity)).setScale(2);
            total = total.add(lineTotal);
            lineItems.add(new OrderItem(product.getId(), product.getName(), product.getPrice(), quantity, lineTotal));
        }
        Instant now = Instant.now(clock);
        String orderNumber = "KB-" + Long.toString(now.toEpochMilli(), 36).toUpperCase(Locale.ROOT) + "-" + UUID.randomUUID().toString().substring(0, 5).toUpperCase(Locale.ROOT);
        BigDecimal received = null;
        BigDecimal change = BigDecimal.ZERO.setScale(2);
        boolean cash = method.equals("CASH");
        if (cash) {
            received = request.amountReceived();
            if (received == null || received.compareTo(total) < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cash received must cover the order total");
            change = received.subtract(total).setScale(2);
        }
        boolean completed = cash || demoPayment;
        ShopOrder order = new ShopOrder(orderNumber, cleanName(request.customerName()), completed ? "COMPLETED" : "PENDING_PAYMENT",
            method, completed ? "PAID" : "PENDING", total, received, change, now);
        lineItems.forEach(order::addItem);
        orders.saveAndFlush(order);
        PaymentRecord payment = new PaymentRecord(order, method, completed ? "PAID" : "PENDING", total, now);
        if (cash) payment.markCashPaid(now);
        else if (demoPayment) payment.markDemoPaid(now);
        payments.save(payment);
        if (completed) reduceStock(order);
        if (!cash && !demoPayment) {
            PayMongoService.Checkout checkout = payMongo.createCheckout(order, method);
            payment.setCheckout(checkout.sessionId(), checkout.checkoutUrl(), Instant.now(clock));
        }
        String activityMessage = cash ? "Cash sale completed: " : demoPayment ? "Online payment completed: " : "Online checkout started: ";
        activity.save(new ActivityLog(activityMessage + orderNumber, now));
        return dto(order, payment);
    }

    @Transactional(readOnly = true)
    public List<OrderDto> list() {
        return orders.findTop20ByOrderByCreatedAtDesc().stream().map(order -> dto(order, payments.findByOrder_OrderNumber(order.getOrderNumber()).orElse(null))).toList();
    }

    @Transactional(readOnly = true)
    public OrderDto get(String orderNumber) {
        ShopOrder order = orders.findByOrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        return dto(order, payments.findByOrder_OrderNumber(orderNumber).orElse(null));
    }

    @Transactional
    public void cancel(String orderNumber) {
        ShopOrder order = orders.findByOrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (!"PENDING_PAYMENT".equals(order.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Only unpaid orders can be cancelled; completed transactions are retained for receipts and reports");
        order.cancelPending();
        payments.findByOrder_OrderNumber(orderNumber).ifPresent(payment -> payment.cancelPending(Instant.now(clock)));
        activity.save(new ActivityLog("Cancelled unpaid order: " + orderNumber, Instant.now(clock)));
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
            reduceStock(order);
            activity.save(new ActivityLog("Online payment confirmed: " + orderNumber, Instant.now(clock)));
        }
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
    public List<PaymentDto> paymentList() {
        return payments.findTop50ByOrderByCreatedAtDesc().stream().map(p -> new PaymentDto(p.getId(), p.getOrder().getOrderNumber(), p.getMethod(), p.getStatus(), p.getAmount(), p.getProviderSessionId(), p.getProviderPaymentId(), p.getCreatedAt(), p.getUpdatedAt(), p.isDemoPayment())).toList();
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
        List<OrderItemDto> items = order.getItems().stream().map(item -> new OrderItemDto(item.getProductId(), item.getProductName(), item.getUnitPrice(), item.getQuantity(), item.getLineTotal())).toList();
        return new OrderDto(order.getId(), order.getOrderNumber(), order.getCustomerName(), order.getStatus(), order.getPaymentMethod(),
            order.getPaymentStatus(), order.getTotal(), order.getAmountReceived(), order.getChangeAmount(), order.getCreatedAt(),
            payment == null ? null : payment.getCheckoutUrl(), items, payment != null && payment.isDemoPayment());
    }
}
