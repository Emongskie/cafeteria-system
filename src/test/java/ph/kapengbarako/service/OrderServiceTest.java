package ph.kapengbarako.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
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
        product = new Product("Kapeng Barako", "Coffee", "Batangas coffee", new BigDecimal("75.50"), null, true, 10);
    }

    private void stubOrderPersistence() {
        when(products.findById(1L)).thenReturn(Optional.of(product));
        when(orders.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(payments.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test void cashOrderIsPaidAndKeepsThePriceSnapshot() {
        stubOrderPersistence();
        var result = service.create(new CreateOrderRequest(List.of(new OrderLineInput(1L, 2)), "CASH", new BigDecimal("200.00"), "Ana"));

        assertEquals("PAID", result.paymentStatus());
        assertEquals("COMPLETED", result.status());
        assertEquals(new BigDecimal("151.00"), result.total());
        assertEquals(new BigDecimal("49.00"), result.changeAmount());
        assertEquals(new BigDecimal("75.50"), result.items().getFirst().unitPrice());
    }

    @Test void onlineOrderStaysPendingUntilProviderCheckout() {
        stubOrderPersistence();
        when(payMongo.configured()).thenReturn(true);
        when(payMongo.createCheckout(any(ShopOrder.class), org.mockito.ArgumentMatchers.eq("GCASH")))
            .thenReturn(new PayMongoService.Checkout("cs_test_123", "https://checkout.paymongo.com/test"));

        var result = service.create(new CreateOrderRequest(List.of(new OrderLineInput(1L, 1)), "GCASH", null, "Ana"));

        assertEquals("PENDING", result.paymentStatus());
        assertEquals("PENDING_PAYMENT", result.status());
        assertEquals("https://checkout.paymongo.com/test", result.checkoutUrl());
        verify(payMongo).createCheckout(any(ShopOrder.class), org.mockito.ArgumentMatchers.eq("GCASH"));
    }

    @Test void onlineCheckoutDoesNotCreateAnOrderWithoutCredentials() {
        when(payMongo.configured()).thenReturn(false);
        var error = assertThrows(ResponseStatusException.class, () -> service.create(
            new CreateOrderRequest(List.of(new OrderLineInput(1L, 1)), "MAYA", null, null)));
        assertEquals(503, error.getStatusCode().value());
        verify(orders, never()).saveAndFlush(any());
    }

    @Test void combinesRepeatedCartLinesBeforeCheckingStock() {
        when(products.findById(1L)).thenReturn(Optional.of(product));
        var error = assertThrows(ResponseStatusException.class, () -> service.create(new CreateOrderRequest(
            List.of(new OrderLineInput(1L, 6), new OrderLineInput(1L, 5)), "CASH", new BigDecimal("1000.00"), null)));
        assertEquals(409, error.getStatusCode().value());
        verify(orders, never()).saveAndFlush(any());
    }
}
