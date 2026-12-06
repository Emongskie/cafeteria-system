package ph.kapengbarako.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import ph.kapengbarako.dto.ApiDtos.CreateOrderRequest;
import ph.kapengbarako.dto.ApiDtos.OrderLineInput;
import ph.kapengbarako.entity.Product;
import ph.kapengbarako.entity.ShopOrder;
import ph.kapengbarako.repository.ActivityLogRepository;
import ph.kapengbarako.repository.OrderRepository;
import ph.kapengbarako.repository.PaymentRepository;
import ph.kapengbarako.repository.ProductRepository;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {
    @Mock OrderRepository orders;
    @Mock ProductRepository products;
    @Mock PaymentRepository payments;
    @Mock ActivityLogRepository activity;
    @Mock PayMongoService payMongo;
    private OrderService service;
    private Product product;

    @BeforeEach void setUp() {
        service = new OrderService(orders, products, payments, activity, payMongo,
            Clock.fixed(Instant.parse("2026-12-05T04:00:00Z"), ZoneId.of("Asia/Manila")));
        product = new Product("Kapeng Barako", "Coffee", "Antipolo coffee", new BigDecimal("75.50"), null, true, 10);
    }

    private CreateOrderRequest request(String method, List<OrderLineInput> items) {
        return new CreateOrderRequest(items, method, null, "Test Customer", "TEST-CONTACT", "Less sugar");
    }

    private void stubOrderPersistence() {
        when(products.findById(1L)).thenReturn(Optional.of(product));
        when(orders.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(payments.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test void customerOrderRequiresVerifiedGatewayPaymentAndKeepsOrderDetails() {
        stubOrderPersistence();
        when(payMongo.configured()).thenReturn(true);
        when(payMongo.createCheckout(any(ShopOrder.class), org.mockito.ArgumentMatchers.eq("GCASH")))
            .thenReturn(new PayMongoService.Checkout("cs_test_123", "https://checkout.paymongo.com/test"));
        var result = service.create(request("GCASH", List.of(new OrderLineInput(1L, 2, "Regular"))));

        assertEquals("PENDING", result.paymentStatus());
        assertEquals("PENDING_PAYMENT", result.status());
        assertEquals("Test Customer", result.customerName());
        assertEquals("TEST-CONTACT", result.contactNumber());
        assertEquals("Less sugar", result.instructions());
        assertEquals(new BigDecimal("151.00"), result.total());
        assertFalse(result.demoPayment());
        assertEquals("Regular", result.items().getFirst().size());
        assertEquals(new BigDecimal("75.50"), result.items().getFirst().unitPrice());
    }

    @Test void onlineOrderStaysPendingUntilProviderCheckout() {
        stubOrderPersistence();
        when(payMongo.configured()).thenReturn(true);
        when(payMongo.createCheckout(any(ShopOrder.class), org.mockito.ArgumentMatchers.eq("GCASH")))
            .thenReturn(new PayMongoService.Checkout("cs_test_123", "https://checkout.paymongo.com/test"));

        var result = service.create(request("GCASH", List.of(new OrderLineInput(1L, 1, "Regular"))));

        assertEquals("PENDING", result.paymentStatus());
        assertEquals("PENDING_PAYMENT", result.status());
        assertEquals("https://checkout.paymongo.com/test", result.checkoutUrl());
        verify(payMongo).createCheckout(any(ShopOrder.class), org.mockito.ArgumentMatchers.eq("GCASH"));
    }

    @Test void onlineCheckoutDoesNotCreateAnOrderWithoutCredentials() {
        when(payMongo.configured()).thenReturn(false);
        var error = assertThrows(ResponseStatusException.class, () -> service.create(
            request("MAYA", List.of(new OrderLineInput(1L, 1, "Regular")))));
        assertEquals(503, error.getStatusCode().value());
        verify(orders, never()).saveAndFlush(any());
    }

    @Test void rejectsCashAndCombinesRepeatedCartLinesBeforeCheckingStock() {
        when(payMongo.configured()).thenReturn(true);
        var cashError = assertThrows(ResponseStatusException.class, () -> service.create(request("CASH", List.of(new OrderLineInput(1L,1,"Regular")))));
        assertEquals(400, cashError.getStatusCode().value());
        when(products.findById(1L)).thenReturn(Optional.of(product));
        when(payMongo.configured()).thenReturn(true);
        var error = assertThrows(ResponseStatusException.class, () -> service.create(new CreateOrderRequest(
            List.of(new OrderLineInput(1L, 6, "Regular"), new OrderLineInput(1L, 5, "Regular")), "GCASH", null, "Test Customer", "TEST-CONTACT", null)));
        assertEquals(409, error.getStatusCode().value());
        verify(orders, never()).saveAndFlush(any());
    }
}

