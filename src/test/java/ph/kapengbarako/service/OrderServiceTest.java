package ph.kapengbarako.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import ph.kapengbarako.dto.ApiDtos.CreateOrderRequest;
import ph.kapengbarako.dto.ApiDtos.OrderLineInput;
import ph.kapengbarako.entity.PaymentRecord;
import ph.kapengbarako.entity.CustomerRecord;
import ph.kapengbarako.entity.Product;
import ph.kapengbarako.entity.ShopOrder;
import ph.kapengbarako.repository.ActivityLogRepository;
import ph.kapengbarako.repository.CustomerRecordRepository;
import ph.kapengbarako.repository.OrderRepository;
import ph.kapengbarako.repository.PaymentRepository;
import ph.kapengbarako.repository.ProductRepository;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {
    @Mock OrderRepository orders;
    @Mock ProductRepository products;
    @Mock PaymentRepository payments;
    @Mock ActivityLogRepository activity;
    @Mock CustomerRecordRepository customers;
    private OrderService service;
    private Product product;

    @BeforeEach void setUp() {
        service = new OrderService(orders, products, payments, activity,
            Clock.fixed(Instant.parse("2026-12-05T04:00:00Z"), ZoneId.of("Asia/Manila")), customers);
        product = new Product("Kapeng Barako", "Coffee", "Antipolo coffee", new BigDecimal("75.50"), null, true, 10);
        org.springframework.test.util.ReflectionTestUtils.setField(product, "id", 1L);
    }

    private CreateOrderRequest request(String method) {
        return new CreateOrderRequest(List.of(new OrderLineInput(1L, 2, "Medium")), method,
            null, "Test Customer", "TEST-CONTACT", "Less sugar");
    }

    private void stubPersistence() {
        when(products.findById(1L)).thenReturn(Optional.of(product));
        when(orders.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(payments.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @Test void onlineOrdersWaitForOwnerPaymentVerification() {
        stubPersistence();
        for (String method : List.of("GCASH", "MAYA", "CARD")) {
            var result = service.create(request(method));
            assertTrue(result.orderNumber().startsWith("KB-"));
            assertEquals("PENDING", result.paymentStatus());
            assertEquals("PENDING_CONFIRMATION", result.status());
            assertFalse(result.simulated());
            assertEquals(new BigDecimal("151.00"), result.total());
            assertEquals("Test Customer", result.customerName());
            assertEquals("TEST-CONTACT", result.contactNumber());
            assertEquals("Medium", result.items().getFirst().size());
            assertNotNull(result.createdAt());
        }
        verify(payments, org.mockito.Mockito.times(3)).save(any(PaymentRecord.class));
    }

    @Test void cashOrderCanBeApprovedWithoutFalselyMarkingPaymentPaid() {
        stubPersistence();
        var result = service.create(request("CASH"));
        assertEquals("PENDING_PAYMENT", result.paymentStatus());
        assertEquals("PENDING_CONFIRMATION", result.status());
        assertFalse(result.simulated());

        ArgumentCaptor<ShopOrder> orderCaptor = ArgumentCaptor.forClass(ShopOrder.class);
        ArgumentCaptor<PaymentRecord> paymentCaptor = ArgumentCaptor.forClass(PaymentRecord.class);
        verify(orders).saveAndFlush(orderCaptor.capture());
        verify(payments).save(paymentCaptor.capture());
        ShopOrder savedOrder = orderCaptor.getValue();
        PaymentRecord savedPayment = paymentCaptor.getValue();
        when(orders.findByOrderNumber(result.orderNumber())).thenReturn(Optional.of(savedOrder));
        when(payments.findByOrder_OrderNumber(result.orderNumber())).thenReturn(Optional.of(savedPayment));

        var approved = service.updateStatus(result.orderNumber(), "CONFIRMED", null);
        assertEquals("CONFIRMED", approved.status());
        assertEquals("PENDING_PAYMENT", approved.paymentStatus());
        assertEquals(8, product.getStockQuantity());
        var paid = service.confirmCashPayment(result.orderNumber());
        assertEquals("PAID", paid.paymentStatus());
        assertEquals("CONFIRMED", paid.status());
        assertEquals("PAID", savedPayment.getStatus());
        assertEquals(409, org.junit.jupiter.api.Assertions.assertThrows(ResponseStatusException.class,
            () -> service.confirmCashPayment(result.orderNumber())).getStatusCode().value());
    }

    @Test void onlinePaymentIsMarkedPaidOnlyAfterOwnerVerification() {
        stubPersistence();
        var result = service.create(request("MAYA"));
        ArgumentCaptor<ShopOrder> orderCaptor=ArgumentCaptor.forClass(ShopOrder.class);
        ArgumentCaptor<PaymentRecord> paymentCaptor=ArgumentCaptor.forClass(PaymentRecord.class);
        verify(orders).saveAndFlush(orderCaptor.capture());verify(payments).save(paymentCaptor.capture());
        ShopOrder savedOrder=orderCaptor.getValue();PaymentRecord savedPayment=paymentCaptor.getValue();
        when(orders.findByOrderNumber(result.orderNumber())).thenReturn(Optional.of(savedOrder));
        when(payments.findByOrder_OrderNumber(result.orderNumber())).thenReturn(Optional.of(savedPayment));
        assertEquals("PENDING", savedPayment.getStatus());
        assertEquals(10, product.getStockQuantity());
        var verified=service.verifyOnlinePayment(result.orderNumber());
        assertEquals("PAID", verified.paymentStatus());
        assertEquals("PENDING_CONFIRMATION", verified.status());
        assertEquals("PAID", savedPayment.getStatus());
        assertEquals(null, savedPayment.getProviderPaymentId());
        assertEquals(10, product.getStockQuantity());
        assertEquals(409, org.junit.jupiter.api.Assertions.assertThrows(ResponseStatusException.class,
            () -> service.verifyOnlinePayment(result.orderNumber())).getStatusCode().value());
        verify(payments).save(any(PaymentRecord.class));
    }

    @Test void rejectsUnknownMethodsBeforeSavingAnOrder() {
        var error = org.junit.jupiter.api.Assertions.assertThrows(ResponseStatusException.class,
            () -> service.create(request("BANK_TRANSFER")));
        assertEquals(400, error.getStatusCode().value());
        verify(orders, never()).saveAndFlush(any());
    }

    @Test void serverAppliesConfiguredSizePriceAndRejectsMissingDrinkSize() {
        product.setSizes(List.of("Small", "Medium", "Large"));
        product.setSizePrices(java.util.Map.of("Small", new BigDecimal("89.00"), "Medium", new BigDecimal("109.00"), "Large", new BigDecimal("129.00")));
        stubPersistence();
        var request = new CreateOrderRequest(List.of(new OrderLineInput(1L, 2, "Large")), "CASH",
            null, "Test Customer", "TEST-CONTACT", null);
        var result = service.create(request);
        assertEquals(new BigDecimal("258.00"), result.total());
        assertEquals(new BigDecimal("129.00"), result.items().getFirst().unitPrice());
        var missingSize = new CreateOrderRequest(List.of(new OrderLineInput(1L, 1, null)), "CASH",
            null, "Test Customer", "TEST-CONTACT", null);
        assertEquals(400, org.junit.jupiter.api.Assertions.assertThrows(ResponseStatusException.class,
            () -> service.create(missingSize)).getStatusCode().value());
    }

    @Test void normalizesPhilippineContactNumbersForStableCustomerIdentity() {
        assertEquals("09171234567", OrderService.customerKey("+63 917-123-4567"));
        assertEquals("09171234567", OrderService.customerKey("0917 123 4567"));
    }

    @Test void customerDirectoryAndHistoryAggregateAllOrdersByNormalizedContact() {
        stubPersistence();
        var created = service.create(request("GCASH"));
        ArgumentCaptor<ShopOrder> orderCaptor = ArgumentCaptor.forClass(ShopOrder.class);
        ArgumentCaptor<PaymentRecord> paymentCaptor = ArgumentCaptor.forClass(PaymentRecord.class);
        verify(orders).saveAndFlush(orderCaptor.capture());
        verify(payments).save(paymentCaptor.capture());
        ShopOrder savedOrder = orderCaptor.getValue();
        savedOrder.setCustomerDetails("+63 917-123-4567", savedOrder.getInstructions());
        CustomerRecord savedCustomer = new CustomerRecord("Test Customer", "+63 917-123-4567", "09171234567");
        org.springframework.test.util.ReflectionTestUtils.setField(savedCustomer, "id", 1L);
        savedOrder.setCustomer(savedCustomer);
        PaymentRecord savedPayment = paymentCaptor.getValue();
        when(orders.findByOrderNumber(created.orderNumber())).thenReturn(Optional.of(savedOrder));
        when(payments.findByOrder_OrderNumber(created.orderNumber())).thenReturn(Optional.of(savedPayment));
        service.verifyOnlinePayment(created.orderNumber());
        when(orders.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(savedOrder));
        when(orders.findAllByCustomer_IdOrderByCreatedAtDesc(1L)).thenReturn(List.of(savedOrder));
        when(payments.findByOrder_OrderNumber(created.orderNumber())).thenReturn(Optional.of(savedPayment));
        when(customers.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(savedCustomer));
        when(customers.findById(1L)).thenReturn(Optional.of(savedCustomer));

        var customers = service.customers();
        assertEquals(1, customers.size());
        assertEquals(1L, customers.getFirst().customerId());
        assertEquals(1, customers.getFirst().orderCount());
        assertEquals(new BigDecimal("151.00"), customers.getFirst().totalSpent());

        var history = service.customerDetails(1L);
        assertEquals("Test Customer", history.customer().name());
        assertEquals(1, history.orders().size());
        assertEquals("Medium", history.orders().getFirst().items().getFirst().size());
    }

    @Test void cashConfirmationCannotBeUsedForAnOnlineOrder() {
        stubPersistence();
        var online = service.create(request("GCASH"));
        ArgumentCaptor<ShopOrder> captor = ArgumentCaptor.forClass(ShopOrder.class);
        verify(orders).saveAndFlush(captor.capture());
        when(orders.findByOrderNumber(online.orderNumber())).thenReturn(Optional.of(captor.getValue()));
        assertEquals(409, org.junit.jupiter.api.Assertions.assertThrows(ResponseStatusException.class,
            () -> service.confirmCashPayment(online.orderNumber())).getStatusCode().value());
    }

    @Test void customerReceiptCompletesPaidReadyToServeOrderOnlyOnce() {
        stubPersistence();
        var created = service.create(request("GCASH"));
        ArgumentCaptor<ShopOrder> orderCaptor = ArgumentCaptor.forClass(ShopOrder.class);
        ArgumentCaptor<PaymentRecord> paymentCaptor = ArgumentCaptor.forClass(PaymentRecord.class);
        verify(orders).saveAndFlush(orderCaptor.capture());
        verify(payments).save(paymentCaptor.capture());
        ShopOrder savedOrder = orderCaptor.getValue();
        PaymentRecord savedPayment = paymentCaptor.getValue();
        when(orders.findByOrderNumber(created.orderNumber())).thenReturn(Optional.of(savedOrder));
        when(payments.findByOrder_OrderNumber(created.orderNumber())).thenReturn(Optional.of(savedPayment));
        when(orders.findByTrackingToken(savedOrder.getTrackingToken())).thenReturn(Optional.of(savedOrder));

        service.verifyOnlinePayment(created.orderNumber());
        service.updateStatus(created.orderNumber(), "CONFIRMED", null);
        service.updateStatus(created.orderNumber(), "PREPARING", null);
        service.updateStatus(created.orderNumber(), "READY_TO_SERVE", null);
        var completed = service.confirmCustomerReceipt(savedOrder.getTrackingToken(), true);

        assertEquals("COMPLETED", completed.status());
        assertEquals("COMPLETED", savedOrder.getStatus());
        assertEquals("COMPLETED", service.confirmCustomerReceipt(savedOrder.getTrackingToken(), true).status());
    }

    @Test void deletingAnOrderAlsoDeletesItsPaymentRecord() {
        ShopOrder savedOrder = new ShopOrder("KB-DELETE-1", "Test Customer", "COMPLETED", "GCASH", "PAID",
            new BigDecimal("10.00"), null, BigDecimal.ZERO, Instant.parse("2026-12-05T04:00:00Z"));
        PaymentRecord savedPayment = new PaymentRecord(savedOrder, "GCASH", "PAID", new BigDecimal("10.00"), savedOrder.getCreatedAt());
        when(orders.findByOrderNumber("KB-DELETE-1")).thenReturn(Optional.of(savedOrder));
        when(payments.findByOrder_OrderNumber("KB-DELETE-1")).thenReturn(Optional.of(savedPayment));

        service.deleteOrder("KB-DELETE-1");

        verify(payments).delete(savedPayment);
        verify(orders).delete(savedOrder);
    }

    @Test void keepsSavedCustomerProfilesAfterTheirOrdersAreDeleted() {
        CustomerRecord profile = new CustomerRecord("Returning Customer", "0917 123 4567", "09171234567");
        org.springframework.test.util.ReflectionTestUtils.setField(profile, "id", 5L);
        when(customers.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(profile));
        when(orders.findAllByOrderByCreatedAtDesc()).thenReturn(List.of());

        var directory = service.customers();

        assertEquals(1, directory.size());
        assertEquals("Returning Customer", directory.getFirst().name());
        assertEquals(0, directory.getFirst().orderCount());
        assertTrue(directory.getFirst().orderNumbers().isEmpty());
    }
}
