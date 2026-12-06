package ph.kapengbarako.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import ph.kapengbarako.dto.ApiDtos.OwnerDto;
import ph.kapengbarako.dto.ApiDtos.OrderDto;
import ph.kapengbarako.entity.ShopOrder;
import ph.kapengbarako.repository.OrderRepository;
import ph.kapengbarako.repository.OwnerProfileRepository;
import ph.kapengbarako.repository.PaymentRepository;

@Service
public class ReceiptService {
    private static final ZoneId PHT = ZoneId.of("Asia/Manila");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a 'PHT'", Locale.ENGLISH).withZone(PHT);
    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final OwnerProfileRepository profiles;
    private final Clock clock;
    public ReceiptService(OrderRepository orders, PaymentRepository payments, OwnerProfileRepository profiles, Clock clock) {
        this.orders = orders; this.payments = payments; this.profiles = profiles; this.clock = clock;
    }

    public byte[] createPdf(String orderNumber) {
        ShopOrder order = orders.findByOrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (payments.findByOrder_OrderNumber(orderNumber).isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT, "The saved payment record is not available for this order");
        OwnerDto profile = profiles.findById(1L).map(p -> new OwnerDto(p.getName(), p.getTagline(), p.getPhotoUrl(), p.getLocation()))
            .orElse(new OwnerDto("Owner", "Para sa puso mong ginago.", "/icon.svg", "Antipolo City, Rizal, Philippines"));
        OrderDto dto = OrderService.dto(order, payments.findByOrder_OrderNumber(orderNumber).orElse(null));
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            int pageCount = Math.max(1, (dto.items().size() + 11) / 12);
            int itemIndex = 0;
            for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
                PDPage page = new PDPage(PDRectangle.A5);
                document.addPage(page);
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    float y = writeHeader(stream, dto, profile, pageIndex + 1, pageCount);
                    int end = Math.min(dto.items().size(), itemIndex + 12);
                    while (itemIndex < end) {
                        var item = dto.items().get(itemIndex++);
                        text(stream, shorten(item.name() + " (" + item.size() + ")", 29), 42, y, 8, false);
                        text(stream, Integer.toString(item.quantity()), 226, y, 8, false);
                        text(stream, "PHP " + item.unitPrice().toPlainString(), 266, y, 8, false);
                        text(stream, "PHP " + item.lineTotal().toPlainString(), 350, y, 8, false);
                        y -= 18;
                    }
                    if (pageIndex == pageCount - 1) {
                        y -= 3;
                        text(stream, "SUBTOTAL", 262, y, 9, false); text(stream, "PHP " + dto.total().toPlainString(), 350, y, 9, false); y -= 17;
                        text(stream, "TOTAL", 262, y, 11, true); text(stream, "PHP " + dto.total().toPlainString(), 350, y, 11, true); y -= 18;
                        text(stream, "Customer: " + shorten(dto.customerName() == null ? "Customer" : dto.customerName(), 36), 42, y, 8, false); y -= 13;
                        text(stream, "Contact: " + shorten(dto.contactNumber() == null ? "—" : dto.contactNumber(), 35), 42, y, 8, false); y -= 13;
                        text(stream, "Payment: " + dto.paymentMethod() + " · Status: " + paymentStatus(dto.paymentStatus()), 42, y, 8, false); y -= 13;
                        if (dto.simulated()) { text(stream, "SIMULATED RESULT · NO MONEY CHARGED OR TRANSFERRED", 42, y, 7, false); y -= 13; }
                        text(stream, "Order status: " + dto.status(), 42, y, 8, false); y -= 13;
                        if (dto.instructions() != null && !dto.instructions().isBlank()) { text(stream, "Notes: " + shorten(dto.instructions(), 60), 42, y, 8, false); y -= 13; }
                        text(stream, "Location: " + shorten(profile.location(), 42), 42, y, 8, false); y -= 16;
                        text(stream, "Salamat sa pagbisita!", 42, y, 10, true);
                    }
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not create receipt PDF", e);
        }
    }

    private static float writeHeader(PDPageContentStream stream, OrderDto order, OwnerDto profile, int page, int pageCount) throws IOException {
        float y = 555;
        text(stream, "KAPENG BARAKO", 42, y, 20, true); y -= 22;
        text(stream, profile.tagline(), 42, y, 10, false); y -= 13;
        text(stream, profile.location(), 42, y, 8, false); y -= 20;
        text(stream, "RECEIPT  " + order.orderNumber(), 42, y, 11, true); y -= 16;
        text(stream, DATE.format(order.createdAt()), 42, y, 9, false); y -= 24;
        text(stream, "ITEM / SIZE", 42, y, 8, true); text(stream, "QTY", 226, y, 8, true);
        text(stream, "UNIT", 266, y, 8, true); text(stream, "AMOUNT", 350, y, 8, true); y -= 17;
        if (pageCount > 1) text(stream, "PAGE " + page + " OF " + pageCount, 330, 555, 8, false);
        return y;
    }

    private static String shorten(String value, int max) { return value.length() <= max ? value : value.substring(0, max - 3) + "..."; }
    private static String paymentStatus(String status) { return "PENDING_PAYMENT".equals(status) ? "Pending Payment" : status; }
    private static void text(PDPageContentStream stream, String value, float x, float y, int size, boolean bold) throws IOException {
        String safe = value.replace("₱", "PHP ").replace("…", "...").replaceAll("[^\\x20-\\x7E]", "?");
        stream.beginText();
        stream.setFont(new PDType1Font(bold ? Standard14Fonts.FontName.HELVETICA_BOLD : Standard14Fonts.FontName.HELVETICA), size);
        stream.newLineAtOffset(x, y); stream.showText(safe); stream.endText();
    }
}

