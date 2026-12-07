package ph.kapengbarako.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import ph.kapengbarako.dto.ApiDtos.CreateOrderRequest;
import ph.kapengbarako.dto.ApiDtos.OrderLineInput;
import ph.kapengbarako.entity.Product;
import ph.kapengbarako.repository.ActivityLogRepository;
import ph.kapengbarako.repository.CustomerRecordRepository;
import ph.kapengbarako.repository.OrderRepository;
import ph.kapengbarako.repository.PaymentRepository;
import ph.kapengbarako.repository.ProductRepository;

@DataJpaTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:order-approval;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class OrderApprovalPersistenceTest {
    @Autowired OrderRepository orders;
    @Autowired ProductRepository products;
    @Autowired PaymentRepository payments;
    @Autowired ActivityLogRepository activity;
    @Autowired CustomerRecordRepository customers;

    private OrderService service;
    private Product product;

    @BeforeEach void setUp() {
        service = new OrderService(orders, products, payments, activity,
            Clock.fixed(Instant.parse("2026-12-07T04:00:00Z"), ZoneId.of("Asia/Manila")), customers);
        product = products.saveAndFlush(new Product("Barako Latte", "Coffee", "Fresh coffee", new BigDecimal("85.00"), null, true, 6));
        product.setSizes(List.of("Small", "Medium", "Large"));
        product.setSizePrices(Map.of("Small", new BigDecimal("75.00"), "Medium", new BigDecimal("85.00"), "Large", new BigDecimal("95.00")));
        products.flush();
    }

    @Test void onlineOrderWaitsForOwnerPaymentVerificationAndOrderApproval() {
        var request = new CreateOrderRequest(List.of(new OrderLineInput(product.getId(), 2, "Medium")), "GCASH",
            null, "Test Customer", "09170000000", null);
        var submitted = service.create(request);
        var savedOrder = orders.findByOrderNumber(submitted.orderNumber()).orElseThrow();
        var savedPayment = payments.findByOrder_OrderNumber(submitted.orderNumber()).orElseThrow();

        assertEquals("PENDING_CONFIRMATION", savedOrder.getStatus());
        assertEquals("PENDING", savedPayment.getStatus());
        assertFalse(savedPayment.isSimulated());
        assertEquals(6, product.getStockQuantity());

        service.verifyOnlinePayment(submitted.orderNumber());
        assertEquals("PAID", savedPayment.getStatus());
        assertEquals("PENDING_CONFIRMATION", savedOrder.getStatus());
        assertEquals(6, product.getStockQuantity());

        service.updateStatus(submitted.orderNumber(), "CONFIRMED", null);
        assertEquals("CONFIRMED", savedOrder.getStatus());
        assertEquals(4, product.getStockQuantity());
        assertEquals("Barako Latte", savedOrder.getItems().getFirst().getProductName());
    }

    @Test void cashOrderCanBeApprovedWhilePaymentRemainsPendingUntilReceiptIsRecorded() {
        var request = new CreateOrderRequest(List.of(new OrderLineInput(product.getId(), 1, "Small")), "CASH",
            null, "Test Customer", "09170000001", null);
        var submitted = service.create(request);
        var savedOrder = orders.findByOrderNumber(submitted.orderNumber()).orElseThrow();
        var savedPayment = payments.findByOrder_OrderNumber(submitted.orderNumber()).orElseThrow();

        service.updateStatus(submitted.orderNumber(), "CONFIRMED", null);
        assertEquals("CONFIRMED", savedOrder.getStatus());
        assertEquals("PENDING_PAYMENT", savedPayment.getStatus());
        assertEquals(5, product.getStockQuantity());

        service.confirmCashPayment(submitted.orderNumber());
        assertEquals("PAID", savedPayment.getStatus());
        assertEquals("PAID", savedOrder.getPaymentStatus());
        assertEquals("CONFIRMED", savedOrder.getStatus());
    }

    @Test void customerIdentityAndTrackingPersistWithoutMergingDifferentNamesOnSharedPhone() {
        var firstRequest = new CreateOrderRequest(List.of(new OrderLineInput(product.getId(), 1, "Small")), "CASH",
            null, "Goku", "09170000002", null);
        var first = service.submit(firstRequest, "request-goku-1");
        var retry = service.submit(firstRequest, "request-goku-1");
        assertEquals(first.orderNumber(), retry.orderNumber());
        assertEquals(first.trackingToken(), retry.trackingToken());
        assertEquals(1, orders.count());

        var secondRequest = new CreateOrderRequest(List.of(new OrderLineInput(product.getId(), 1, "Small")), "CASH",
            null, "Betlog", "09170000002", null);
        var second = service.submit(secondRequest, "request-betlog-1");
        var savedFirst = orders.findByOrderNumber(first.orderNumber()).orElseThrow();
        var savedSecond = orders.findByOrderNumber(second.orderNumber()).orElseThrow();
        assertEquals(2, customers.count());
        assertFalse(savedFirst.getCustomer().getId().equals(savedSecond.getCustomer().getId()));
        assertEquals("Goku", service.track(first.trackingToken()).customerName());

        service.updateStatus(first.orderNumber(), "CONFIRMED", null);
        service.updateStatus(first.orderNumber(), "PREPARING", null);
        service.updateStatus(first.orderNumber(), "READY_TO_SERVE", null);
        var received = service.confirmCustomerReceipt(first.trackingToken(), true);
        assertEquals("COMPLETED", received.status());
        assertEquals("COMPLETED", orders.findByOrderNumber(first.orderNumber()).orElseThrow().getStatus());
    }
}
