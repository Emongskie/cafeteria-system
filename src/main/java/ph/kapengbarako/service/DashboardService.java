package ph.kapengbarako.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ph.kapengbarako.dto.ApiDtos.ActivityDto;
import ph.kapengbarako.dto.ApiDtos.DashboardDto;
import ph.kapengbarako.dto.ApiDtos.SalesPointDto;
import ph.kapengbarako.dto.ApiDtos.SalesReportDto;
import ph.kapengbarako.entity.ShopOrder;
import ph.kapengbarako.entity.Product;
import ph.kapengbarako.repository.ActivityLogRepository;
import ph.kapengbarako.repository.OrderRepository;
import ph.kapengbarako.repository.ProductRepository;
import ph.kapengbarako.repository.PaymentRepository;
import ph.kapengbarako.repository.OrderItemRepository;

@Service
public class DashboardService {
    private final OrderRepository orders;
    private final ProductRepository products;
    private final ActivityLogRepository activities;
    private final OrderService orderService;
    private final PaymentRepository payments;
    private final OrderItemRepository orderItems;
    private final Clock clock;
    public DashboardService(OrderRepository orders, ProductRepository products, ActivityLogRepository activities, OrderService orderService, PaymentRepository payments, OrderItemRepository orderItems, Clock clock) {
        this.orders = orders; this.products = products; this.activities = activities; this.orderService = orderService; this.payments = payments; this.orderItems = orderItems; this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DashboardDto summary() {
        LocalDate today = LocalDate.now(clock);
        var start = today.atStartOfDay(clock.getZone()).toInstant();
        var next = today.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        List<ShopOrder> todayOrders = orders.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(start, next);
        BigDecimal sales = BigDecimal.ZERO.setScale(2);
        long count = 0;
        var methods = new LinkedHashMap<String, BigDecimal>();
        for (String method : List.of("GCASH", "MAYA", "CARD", "CASH")) methods.put(method, BigDecimal.ZERO.setScale(2));
        for (ShopOrder order : todayOrders) {
            if (!validSale(order)) continue;
            sales = sales.add(order.getTotal()); count++;
            methods.merge(order.getPaymentMethod(), order.getTotal(), BigDecimal::add);
        }
        var overview = new java.util.ArrayList<SalesPointDto>();
        for (int daysAgo = 6; daysAgo >= 0; daysAgo--) {
            LocalDate day = today.minusDays(daysAgo);
            var from = day.atStartOfDay(clock.getZone()).toInstant();
            var to = day.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
            BigDecimal total = orders.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(from, to).stream()
                .filter(this::validSale).map(ShopOrder::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
            overview.add(new SalesPointDto(day.format(DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)), total));
        }
        var recentActivity = activities.findTop10ByOrderByOccurredAtDesc().stream().map(a -> new ActivityDto(a.getMessage(), a.getOccurredAt())).toList();
        List<ShopOrder> allOrders = orders.findAllByOrderByCreatedAtDesc();
        long activeOrders = allOrders.stream().filter(order -> !List.of("COMPLETED", "CANCELLED").contains(order.getStatus())).count();
        long pendingOrders = allOrders.stream().filter(order -> List.of("PENDING_CONFIRMATION", "PENDING", "PENDING_PAYMENT").contains(order.getStatus())).count();
        long completedOrders = allOrders.stream().filter(order -> "COMPLETED".equals(order.getStatus())).count();
        List<Product> catalog = products.findAll();
        long lowStockProducts = catalog.stream().filter(product -> product.getStockQuantity() != null
            && product.getStockQuantity() > 0 && product.getStockQuantity() <= product.getReorderLevel()).count();
        long noStockProducts = catalog.stream().filter(product -> product.getStockQuantity() != null && product.getStockQuantity() == 0).count();
        return new DashboardDto(sales, count, products.count(), List.of(), methods, overview, recentActivity,
            activeOrders, pendingOrders, completedOrders, lowStockProducts, noStockProducts);
    }

    @Transactional(readOnly = true)
    public SalesReportDto report(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from) || java.time.temporal.ChronoUnit.DAYS.between(from, to) > 366)
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Choose a report range up to 366 days");
        var start = from.atStartOfDay(clock.getZone()).toInstant();
        var end = to.plusDays(1).atStartOfDay(clock.getZone()).toInstant();
        List<ShopOrder> range = orders.findByCreatedAtGreaterThanEqualAndCreatedAtLessThanOrderByCreatedAtAsc(start, end);
        var methods = new LinkedHashMap<String, BigDecimal>();
        for (String method : List.of("GCASH", "MAYA", "CARD", "CASH")) methods.put(method, BigDecimal.ZERO.setScale(2));
        var completed = range.stream().filter(this::validSale).toList();
        completed.forEach(o -> methods.merge(o.getPaymentMethod(), o.getTotal(), BigDecimal::add));
        BigDecimal total = completed.stream().map(ShopOrder::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        var best = orderItems.findBestSeller(start, end).orElse(null);
        return new SalesReportDto(total, completed.size(), methods, best == null ? null : best.getProductId(),
            best == null ? null : best.getProductName(), best == null ? 0 : best.getQuantity());
    }

    private boolean validSale(ShopOrder order) {
        if (!"PAID".equals(order.getPaymentStatus()) || !"COMPLETED".equals(order.getStatus())) return false;
        return payments.findByOrder_OrderNumber(order.getOrderNumber()).map(payment -> !payment.isSimulated() && "PAID".equals(payment.getStatus())).orElse(false);
    }
}

