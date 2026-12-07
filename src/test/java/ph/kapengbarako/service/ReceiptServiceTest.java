package ph.kapengbarako.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ph.kapengbarako.entity.OrderItem;
import ph.kapengbarako.entity.ShopOrder;
import ph.kapengbarako.entity.PaymentRecord;
import ph.kapengbarako.repository.OrderRepository;
import ph.kapengbarako.repository.OwnerProfileRepository;
import ph.kapengbarako.repository.PaymentRepository;
import ph.kapengbarako.repository.ShopSettingsRepository;

@ExtendWith(MockitoExtension.class)
class ReceiptServiceTest {
    @Mock OrderRepository orders;
    @Mock PaymentRepository payments;
    @Mock OwnerProfileRepository profiles;
    @Mock ShopSettingsRepository settings;

    @Test void createsDownloadablePdfForPaidReceipt() throws Exception {
        var order = new ShopOrder("KB-TEST-1", "Test Customer", "COMPLETED", "GCASH", "PAID", new BigDecimal("151.00"),
            null, null, Instant.parse("2026-12-05T04:00:00Z"));
        order.addItem(new OrderItem(1L, "Kapeng Barako", new BigDecimal("75.50"), 2, new BigDecimal("151.00")));
        when(orders.findByOrderNumber("KB-TEST-1")).thenReturn(Optional.of(order));
        var payment = new PaymentRecord(order,"GCASH","PENDING",new BigDecimal("151.00"),Instant.parse("2026-12-05T04:00:00Z"));
        payment.markPaid("pay_test_1",Instant.parse("2026-12-05T04:00:00Z"));
        when(payments.findByOrder_OrderNumber("KB-TEST-1")).thenReturn(Optional.of(payment));
        when(profiles.findById(1L)).thenReturn(Optional.empty());
        var service = new ReceiptService(orders, payments, profiles, settings,
            Clock.fixed(Instant.parse("2026-12-05T04:00:00Z"), ZoneId.of("Asia/Manila")));

        byte[] pdf = service.createPdf("KB-TEST-1");
        String signature = new String(pdf, 0, 5, java.nio.charset.StandardCharsets.US_ASCII);
        assertTrue(signature.startsWith("%PDF-"));
        try (var document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(document);
            assertTrue(text.contains("Kapeng Barako"));
            assertTrue(text.contains("05 Dec 2026, 12:00 PM PHT"));
            assertTrue(text.contains("PHP 151.00"));
            assertTrue(text.contains("Test Customer"));
            assertTrue(text.contains("Antipolo City"));
            assertTrue(text.contains("WE'D LOVE YOUR FEEDBACK!"));
            assertTrue(text.contains("Scan this QR code and let us know about your experience."));
            int feedbackImages = 0;
            boolean brandLogoPresent = false;
            var resources = document.getPage(0).getResources();
            for (var name : resources.getXObjectNames()) {
                if (resources.getXObject(name) instanceof org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject image) {
                    if (image.getWidth() == 407 && image.getHeight() == 399) feedbackImages++;
                    if (image.getWidth() == 1254 && image.getHeight() == 1254) brandLogoPresent = true;
                }
            }
            assertEquals(1, feedbackImages);
            assertTrue(brandLogoPresent);
            assertNotNull(text);
        }
    }

    @Test void largeReceiptKeepsEveryItemAcrossPages() throws Exception {
        var order = new ShopOrder("KB-TEST-LONG", "Walk-in", "COMPLETED", "CARD", "PAID", new BigDecimal("100.00"),
            null, null, Instant.parse("2026-12-05T04:00:00Z"));
        for (int i = 1; i <= 20; i++) {
            order.addItem(new OrderItem((long)i, "Receipt item " + i, new BigDecimal("5.00"), 1, new BigDecimal("5.00")));
        }
        when(orders.findByOrderNumber("KB-TEST-LONG")).thenReturn(Optional.of(order));
        var payment = new PaymentRecord(order,"CARD","PENDING",new BigDecimal("100.00"),Instant.parse("2026-12-05T04:00:00Z"));
        payment.markPaid("pay_test_2",Instant.parse("2026-12-05T04:00:00Z"));
        when(payments.findByOrder_OrderNumber("KB-TEST-LONG")).thenReturn(Optional.of(payment));
        when(profiles.findById(1L)).thenReturn(Optional.empty());
        var service = new ReceiptService(orders, payments, profiles, settings, Clock.systemUTC());

        byte[] pdf = service.createPdf("KB-TEST-LONG");
        try (var document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(document);
            assertEquals(2, document.getNumberOfPages());
            assertTrue(text.contains("Receipt item 1"));
            assertTrue(text.contains("Receipt item 20"));
            assertTrue(text.contains("PHP 5.00"));
            assertTrue(text.contains("PAGE 2 OF 2"));
            assertTrue(text.contains("WE'D LOVE YOUR FEEDBACK!"));
        }
    }

    @Test void includesPendingCashStatusInTheSavedOrderReceipt() throws Exception {
        var order = new ShopOrder("KB-TEST-CASH", "Test Customer", "PENDING_PAYMENT", "CASH", "PENDING_PAYMENT",
            new BigDecimal("75.50"), null, BigDecimal.ZERO, Instant.parse("2026-12-05T04:00:00Z"));
        order.addItem(new OrderItem(1L, "Kapeng Barako", "Regular", new BigDecimal("75.50"), 1, new BigDecimal("75.50")));
        when(orders.findByOrderNumber("KB-TEST-CASH")).thenReturn(Optional.of(order));
        when(payments.findByOrder_OrderNumber("KB-TEST-CASH")).thenReturn(Optional.of(
            new PaymentRecord(order, "CASH", "PENDING_PAYMENT", new BigDecimal("75.50"), Instant.parse("2026-12-05T04:00:00Z"))));
        when(profiles.findById(1L)).thenReturn(Optional.empty());
        var service = new ReceiptService(orders, payments, profiles, settings, Clock.systemUTC());

        byte[] pdf = service.createPdf("KB-TEST-CASH");
        try (var document = org.apache.pdfbox.Loader.loadPDF(pdf)) {
            String text = new org.apache.pdfbox.text.PDFTextStripper().getText(document);
            assertTrue(text.contains("Pending Payment"));
            assertTrue(text.contains("KB-TEST-CASH"));
        }
    }

    @Test void publicReceiptIsBlockedUntilOwnerApprovesOrderAndVerifiesOnlinePayment() {
        Instant created=Instant.parse("2026-12-07T04:00:00Z");
        var order=new ShopOrder("KB-WAITING", "Test Customer", "PENDING_CONFIRMATION", "GCASH", "PENDING",
            new BigDecimal("75.00"), null, BigDecimal.ZERO, created);
        order.addItem(new OrderItem(1L,"Barako Latte","Medium",new BigDecimal("75.00"),1,new BigDecimal("75.00")));
        var payment=new PaymentRecord(order,"GCASH","PENDING",new BigDecimal("75.00"),created);
        when(orders.findByOrderNumber("KB-WAITING")).thenReturn(Optional.of(order));
        when(payments.findByOrder_OrderNumber("KB-WAITING")).thenReturn(Optional.of(payment));
        when(profiles.findById(1L)).thenReturn(Optional.empty());
        var service=new ReceiptService(orders,payments,profiles,settings,Clock.systemUTC());

        assertEquals(409,org.junit.jupiter.api.Assertions.assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->service.createPublicPdf("KB-WAITING")).getStatusCode().value());

        payment.markOwnerVerified(created);order.markPaid();order.updateStatus("CONFIRMED",null);
        byte[] pdf=service.createPublicPdf("KB-WAITING");
        assertTrue(new String(pdf,0,5,java.nio.charset.StandardCharsets.US_ASCII).startsWith("%PDF-"));
    }

    @Test void cashReceiptCanBeShownAfterOrderApprovalWhileCashPaymentRemainsPending() {
        Instant created=Instant.parse("2026-12-07T04:00:00Z");
        var order=new ShopOrder("KB-CASH-APPROVED", "Test Customer", "CONFIRMED", "CASH", "PENDING_PAYMENT",
            new BigDecimal("75.00"), null, BigDecimal.ZERO, created);
        order.addItem(new OrderItem(1L,"Barako Latte","Medium",new BigDecimal("75.00"),1,new BigDecimal("75.00")));
        var payment=new PaymentRecord(order,"CASH","PENDING_PAYMENT",new BigDecimal("75.00"),created);
        when(orders.findByOrderNumber("KB-CASH-APPROVED")).thenReturn(Optional.of(order));
        when(payments.findByOrder_OrderNumber("KB-CASH-APPROVED")).thenReturn(Optional.of(payment));
        when(profiles.findById(1L)).thenReturn(Optional.empty());

        byte[] pdf=new ReceiptService(orders,payments,profiles,settings,Clock.systemUTC()).createPublicPdf("KB-CASH-APPROVED");
        assertTrue(new String(pdf,0,5,java.nio.charset.StandardCharsets.US_ASCII).startsWith("%PDF-"));
    }
}

