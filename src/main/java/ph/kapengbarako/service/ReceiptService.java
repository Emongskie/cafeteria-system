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
        if (!"PAID".equals(order.getPaymentStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "Receipt is available after payment is confirmed");
        OwnerDto profile = profiles.findById(1L).map(p -> new OwnerDto(p.getName(), p.getTagline(), p.getPhotoUrl()))
            .orElse(new OwnerDto("Mark De Salsal", "Para sa puso mong ginago.", "/owner-profile.jpg"));
        OrderDto dto = OrderService.dto(order, payments.findByOrder_OrderNumber(orderNumber).orElse(null));
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            int pageCount = Math.max(1, (dto.items().size() + 15) / 16);
            int itemIndex = 0;
            for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
                PDPage page = new PDPage(PDRectangle.A5);
                document.addPage(page);
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    float y = writeHeader(stream, dto, profile, pageIndex + 1, pageCount);
                    int end = Math.min(dto.items().size(), itemIndex + 16);
                    while (itemIndex < end) {
                        var item = dto.items().get(itemIndex++);
                        text(stream, shorten(item.name(), 26), 42, y, 9, false);
                        text(stream, Integer.toString(item.quantity()), 204, y, 9, false);
                        text(stream, "PHP " + item.unitPrice().toPlainString(), 246, y, 9, false);
                        text(stream, "PHP " + item.lineTotal().toPlainString(), 330, y, 9, false);
                        y -= 17;
                    }
                    if (pageIndex == pageCount - 1) {
                        y -= 3;
                        text(stream, "SUBTOTAL", 250, y, 9, false); text(stream, "PHP " + dto.total().toPlainString(), 330, y, 9, false); y -= 18;
                        text(stream, "TOTAL", 250, y, 11, true); text(stream, "PHP " + dto.total().toPlainString(), 330, y, 11, true); y -= 19;
                        text(stream, "Payment: " + dto.paymentMethod(), 42, y, 9, false); y -= 15;
                        text(stream, "Payment status: PAID", 42, y, 9, false); y -= 15;
                        if (dto.amountReceived() != null) {
                            text(stream, "Cash received: PHP " + dto.amountReceived().toPlainString(), 42, y, 9, false); y -= 15;
                            text(stream, "Change: PHP " + dto.changeAmount().toPlainString(), 42, y, 9, false); y -= 15;
                        }
                        text(stream, "Received by: " + profile.name(), 42, y, 9, false); y -= 24;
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
        text(stream, profile.tagline(), 42, y, 10, false); y -= 25;
        text(stream, "RECEIPT  " + order.orderNumber(), 42, y, 11, true); y -= 16;
        text(stream, DATE.format(order.createdAt()), 42, y, 9, false); y -= 24;
        text(stream, "ITEM", 42, y, 9, true); text(stream, "QTY", 204, y, 9, true);
        text(stream, "UNIT", 246, y, 9, true); text(stream, "AMOUNT", 330, y, 9, true); y -= 17;
        if (pageCount > 1) text(stream, "PAGE " + page + " OF " + pageCount, 330, 555, 8, false);
        return y;
    }

    private static String shorten(String value, int max) { return value.length() <= max ? value : value.substring(0, max - 3) + "..."; }
    private static void text(PDPageContentStream stream, String value, float x, float y, int size, boolean bold) throws IOException {
        String safe = value.replace("₱", "PHP ").replace("…", "...").replaceAll("[^\\x20-\\x7E]", "?");
        stream.beginText();
        stream.setFont(new PDType1Font(bold ? Standard14Fonts.FontName.HELVETICA_BOLD : Standard14Fonts.FontName.HELVETICA), size);
        stream.newLineAtOffset(x, y); stream.showText(safe); stream.endText();
    }
}
