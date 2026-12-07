package ph.kapengbarako.service;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Clock;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import javax.imageio.ImageIO;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ph.kapengbarako.dto.ApiDtos.OwnerDto;
import ph.kapengbarako.dto.ApiDtos.OrderDto;
import ph.kapengbarako.entity.ShopOrder;
import ph.kapengbarako.repository.OrderRepository;
import ph.kapengbarako.repository.OwnerProfileRepository;
import ph.kapengbarako.repository.PaymentRepository;
import ph.kapengbarako.repository.ShopSettingsRepository;

@Service
public class ReceiptService {
    private static final ZoneId PHT = ZoneId.of("Asia/Manila");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a 'PHT'", Locale.ENGLISH).withZone(PHT);
    private static final Color COFFEE = new Color(58, 34, 24);
    private static final Color ESPRESSO = new Color(74, 43, 29);
    private static final Color CREAM = new Color(250, 246, 237);
    private static final Color PAPER = new Color(255, 253, 248);
    private static final Color CARAMEL = new Color(184, 125, 73);
    private static final Color INK = new Color(65, 49, 39);
    private final OrderRepository orders;
    private final PaymentRepository payments;
    private final OwnerProfileRepository profiles;
    private final ShopSettingsRepository settings;
    private final Clock clock;

    public ReceiptService(OrderRepository orders, PaymentRepository payments, OwnerProfileRepository profiles,
                          ShopSettingsRepository settings, Clock clock) {
        this.orders = orders;
        this.payments = payments;
        this.profiles = profiles;
        this.settings = settings;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public byte[] createPdf(String orderNumber) { return createPdf(orderNumber, false); }

    @Transactional(readOnly = true)
    public byte[] createPublicPdf(String orderNumber) { return createPdf(orderNumber, true); }

    @Transactional(readOnly = true)
    public byte[] createTrackedPdf(String trackingToken) {
        ShopOrder order = orders.findByTrackingToken(trackingToken)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order tracking link is invalid"));
        return createPdf(order, true);
    }

    private byte[] createPdf(String orderNumber, boolean customerVisible) {
        ShopOrder order = orders.findByOrderNumber(orderNumber).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        return createPdf(order, customerVisible);
    }

    private byte[] createPdf(ShopOrder order, boolean customerVisible) {
        String orderNumber = order.getOrderNumber();
        var payment = payments.findByOrder_OrderNumber(orderNumber)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.CONFLICT, "The saved payment record is not available for this order"));
        if (customerVisible) {
            boolean approved = java.util.List.of("CONFIRMED", "PREPARING", "READY", "READY_TO_SERVE", "COMPLETED").contains(order.getStatus());
            boolean verifiedPayment = "CASH".equals(order.getPaymentMethod())
                || ("PAID".equals(order.getPaymentStatus()) && "PAID".equals(payment.getStatus()));
            if (!approved || !verifiedPayment)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "The owner has not approved this order and its payment yet");
        }
        OwnerDto profile = profiles.findById(1L).map(p -> new OwnerDto(p.getName(), p.getTagline(), p.getPhotoUrl(), p.getLocation()))
            .orElse(new OwnerDto("Owner", "Para sa puso mong ginago.", "/kapeng-barako-logo.png", "Antipolo City, Rizal, Philippines"));
        var shop = settings.findById(1L).orElse(null);
        OrderDto dto = OrderService.dto(order, payment);

        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDImageXObject feedbackQr = loadFeedbackQr(document);
            PDImageXObject brandLogo = loadBrandLogo(document);
            int pageCount = Math.max(1, (dto.items().size() + 9) / 10);
            int itemIndex = 0;
            for (int pageIndex = 0; pageIndex < pageCount; pageIndex++) {
                PDPage page = new PDPage(PDRectangle.A5);
                document.addPage(page);
                boolean lastPage = pageIndex == pageCount - 1;
                try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                    paintBackground(stream, page);
                    writeHeader(stream, dto, profile, shop == null ? null : shop.getOwnerName(), shop == null ? null : shop.getTelephone(),
                        shop == null ? null : shop.getMobile(), brandLogo, pageIndex + 1, pageCount, page);
                    float y = 374;
                    int end = Math.min(dto.items().size(), itemIndex + 10);
                    while (itemIndex < end) {
                        var item = dto.items().get(itemIndex++);
                        if ((itemIndex & 1) == 0) {
                            stream.setNonStrokingColor(new Color(246, 240, 228));
                            stream.addRect(34, y - 6, 350, 17);
                            stream.fill();
                        }
                        text(stream, shorten(item.name() + " (" + item.size() + ")", 25), 42, y, 8, false, INK);
                        text(stream, Integer.toString(item.quantity()), 218, y, 8, false, INK);
                        rightText(stream, "PHP " + item.unitPrice().toPlainString(), 294, y, 8, false, INK);
                        rightText(stream, "PHP " + item.lineTotal().toPlainString(), 374, y, 8, false, INK);
                        y -= 18;
                    }

                    if (lastPage) {
                        y -= 2;
                        stream.setNonStrokingColor(new Color(239, 229, 211));
                        stream.addRect(34, y - 8, 350, 25);
                        stream.fill();
                        text(stream, "SUBTOTAL", 263, y, 8, false, ESPRESSO);
                        rightText(stream, "PHP " + dto.total().toPlainString(), 374, y, 8, false, ESPRESSO);
                        y -= 19;
                        stream.setNonStrokingColor(COFFEE);
                        stream.addRect(34, y - 9, 350, 27);
                        stream.fill();
                        text(stream, "TOTAL", 252, y, 10, true, Color.WHITE);
                        rightText(stream, "PHP " + dto.total().toPlainString(), 374, y, 10, true, Color.WHITE);
                        y -= 23;
                        text(stream, "Customer: " + shorten(dto.customerName() == null ? "Customer" : dto.customerName(), 30), 42, y, 8, false, INK);
                        text(stream, "Contact: " + shorten(dto.contactNumber() == null ? "" : dto.contactNumber(), 24), 224, y, 8, false, INK); y -= 13;
                        text(stream, "Payment: " + dto.paymentMethod() + " - " + paymentStatus(dto.paymentStatus()), 42, y, 8, false, INK); y -= 13;
                        if (dto.simulated()) {
                            text(stream, "Simulated result - no money charged or transferred.", 42, y, 7, false, new Color(111, 89, 70));
                        }
                        drawFeedback(stream, feedbackQr, page.getMediaBox());
                    }
                }
            }
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not create receipt PDF", e);
        }
    }

    private static PDImageXObject loadFeedbackQr(PDDocument document) throws IOException {
        try (InputStream input = ReceiptService.class.getResourceAsStream("/static/feedback-qr.png")) {
            if (input == null) throw new IOException("Feedback QR image is missing from the application resources");
            BufferedImage qr = ImageIO.read(input);
            if (qr == null) throw new IOException("Feedback QR image could not be decoded");
            return LosslessFactory.createFromImage(document, qr);
        }
    }

    private static PDImageXObject loadBrandLogo(PDDocument document) throws IOException {
        try (InputStream input = ReceiptService.class.getResourceAsStream("/static/kapeng-barako-logo.png")) {
            if (input == null) throw new IOException("Kapeng Barako logo is missing from the application resources");
            BufferedImage logo = ImageIO.read(input);
            if (logo == null) throw new IOException("Kapeng Barako logo could not be decoded");
            return LosslessFactory.createFromImage(document, logo);
        }
    }

    private static void paintBackground(PDPageContentStream stream, PDPage page) throws IOException {
        stream.setNonStrokingColor(CREAM);
        stream.addRect(0, 0, page.getMediaBox().getWidth(), page.getMediaBox().getHeight());
        stream.fill();
    }

    private static void writeHeader(PDPageContentStream stream, OrderDto order, OwnerDto profile, String ownerName,
                                    String telephone, String mobile, PDImageXObject brandLogo, int page,
                                    int pageCount, PDPage pdfPage) throws IOException {
        float width = pdfPage.getMediaBox().getWidth();
        stream.setNonStrokingColor(COFFEE);
        stream.addRect(0, 477, width, 118);
        stream.fill();
        stream.drawImage(brandLogo, 27, 485, 103, 103);
        text(stream, "KAPENG BARAKO", 143, 559, 18, true, new Color(255, 248, 236));
        text(stream, shorten(profile.tagline() == null ? "Para sa puso mong ginago." : profile.tagline(), 36), 144, 539, 8, false, new Color(233, 214, 187));
        text(stream, shorten(profile.location() == null ? "Antipolo City, Rizal, Philippines" : profile.location(), 36), 144, 522, 7, false, new Color(233, 214, 187));
        text(stream, "Owner: " + shorten(ownerName == null || ownerName.isBlank() ? "Owner" : ownerName, 24)
            + "  ·  Tel: " + shorten(telephone == null ? "" : telephone, 16)
            + "  ·  Mobile: " + shorten(mobile == null ? "" : mobile, 16), 144, 505, 6, false, new Color(233, 214, 187));
        text(stream, "CUSTOMER RECEIPT", 38, 454, 8, true, CARAMEL);
        text(stream, order.orderNumber(), 38, 436, 12, true, ESPRESSO);
        text(stream, DATE.format(order.createdAt()), 38, 421, 8, false, new Color(125, 106, 89));
        if (pageCount > 1) text(stream, "PAGE " + page + " OF " + pageCount, width - 83, 454, 7, false, new Color(125, 106, 89));
        stream.setNonStrokingColor(new Color(222, 208, 186));
        stream.addRect(34, 409, 350, 1);
        stream.fill();
        stream.setNonStrokingColor(CARAMEL);
        stream.addRect(34, 386, 350, 18);
        stream.fill();
        text(stream, "ITEM / SIZE", 42, 392, 7, true, Color.WHITE);
        text(stream, "QTY", 218, 392, 7, true, Color.WHITE);
        text(stream, "UNIT", 252, 392, 7, true, Color.WHITE);
        rightText(stream, "AMOUNT", 374, 392, 7, true, Color.WHITE);
    }

    private static void drawCoffeeCup(PDPageContentStream stream) throws IOException {
        stream.setStrokingColor(CARAMEL);
        stream.setLineWidth(2);
        stream.moveTo(46, 548); stream.curveTo(43, 558, 51, 560, 49, 568);
        stream.moveTo(62, 548); stream.curveTo(59, 558, 67, 560, 65, 568);
        stream.stroke();
        stream.setNonStrokingColor(new Color(246, 231, 205));
        stream.addRect(37, 519, 42, 24);
        stream.fill();
        stream.setStrokingColor(new Color(246, 231, 205));
        stream.setLineWidth(4);
        stream.moveTo(79, 538); stream.curveTo(96, 542, 96, 520, 79, 524);
        stream.stroke();
        stream.setStrokingColor(COFFEE);
        stream.setLineWidth(1);
        stream.moveTo(37, 519); stream.lineTo(79, 519); stream.stroke();
        stream.setNonStrokingColor(CARAMEL);
        stream.addRect(42, 522, 32, 4);
        stream.fill();
    }

    private static void drawFeedback(PDPageContentStream stream, PDImageXObject qr, PDRectangle page) throws IOException {
        stream.setNonStrokingColor(PAPER);
        stream.setStrokingColor(new Color(224, 206, 179));
        stream.setLineWidth(1);
        stream.addRect(34, 15, page.getWidth() - 68, 98);
        stream.fillAndStroke();
        centerText(stream, "WE'D LOVE YOUR FEEDBACK!", page.getWidth() / 2, 102, 8, true, ESPRESSO);
        centerText(stream, "Scan this QR code and let us know about your experience.", page.getWidth() / 2, 91, 6, false, new Color(119, 99, 82));
        float qrWidth = 70;
        float qrHeight = qrWidth * qr.getHeight() / qr.getWidth();
        stream.drawImage(qr, (page.getWidth() - qrWidth) / 2, 17, qrWidth, qrHeight);
    }

    private static String shorten(String value, int max) { return value.length() <= max ? value : value.substring(0, max - 3) + "..."; }
    private static String paymentStatus(String status) { return "PENDING_PAYMENT".equals(status) ? "Pending Payment" : status; }

    private static String safeText(String value) {
        return value.replace("₱", "PHP ").replace("…", "...").replaceAll("[^\\x20-\\x7E]", "?");
    }

    private static PDType1Font font(boolean bold) {
        return new PDType1Font(bold ? Standard14Fonts.FontName.HELVETICA_BOLD : Standard14Fonts.FontName.HELVETICA);
    }

    private static void rightText(PDPageContentStream stream, String value, float right, float y, int size, boolean bold, Color color) throws IOException {
        String safe = safeText(value);
        float x = right - font(bold).getStringWidth(safe) * size / 1000f;
        text(stream, safe, x, y, size, bold, color);
    }

    private static void centerText(PDPageContentStream stream, String value, float center, float y, int size, boolean bold, Color color) throws IOException {
        String safe = safeText(value);
        float x = center - font(bold).getStringWidth(safe) * size / 2000f;
        text(stream, safe, x, y, size, bold, color);
    }

    private static void text(PDPageContentStream stream, String value, float x, float y, int size, boolean bold, Color color) throws IOException {
        stream.beginText();
        stream.setNonStrokingColor(color);
        stream.setFont(font(bold), size);
        stream.newLineAtOffset(x, y);
        stream.showText(safeText(value));
        stream.endText();
    }
}

