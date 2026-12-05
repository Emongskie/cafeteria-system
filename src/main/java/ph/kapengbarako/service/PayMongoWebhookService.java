package ph.kapengbarako.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ph.kapengbarako.entity.ProcessedWebhookEvent;
import ph.kapengbarako.repository.ProcessedWebhookRepository;

@Service
public class PayMongoWebhookService {
    private final String webhookSecret;
    private final ObjectMapper mapper;
    private final ProcessedWebhookRepository processed;
    private final OrderService orders;
    private final Clock clock;

    public PayMongoWebhookService(@Value("${app.paymongo.webhook-secret:}") String webhookSecret,
                                  ObjectMapper mapper, ProcessedWebhookRepository processed,
                                  OrderService orders, Clock clock) {
        this.webhookSecret = webhookSecret; this.mapper = mapper; this.processed = processed; this.orders = orders; this.clock = clock;
    }

    public boolean verify(byte[] body, String signatureHeader) {
        if (webhookSecret == null || webhookSecret.isBlank() || signatureHeader == null) return false;
        try {
            Map<String,String> parts = new HashMap<>();
            for (String part : signatureHeader.split(",")) {
                String[] pair = part.trim().split("=", 2);
                if (pair.length == 2) parts.put(pair[0], pair[1]);
            }
            String timestamp = parts.get("t");
            if (timestamp == null || Long.parseLong(timestamp) <= 0) return false;
            String message = timestamp + "." + new String(body, StandardCharsets.UTF_8);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] expected = mac.doFinal(message.getBytes(StandardCharsets.UTF_8));
            String signatureField;
            try { signatureField = mapper.readTree(body).path("data").path("attributes").path("livemode").asBoolean() ? "li" : "te"; }
            catch (Exception ignored) { return false; }
            String suppliedHex = parts.get(signatureField);
            if (suppliedHex == null || suppliedHex.isBlank()) return false;
            return MessageDigest.isEqual(expected, java.util.HexFormat.of().parseHex(suppliedHex));
        } catch (Exception e) { return false; }
    }

    @Transactional
    public void process(byte[] body) throws Exception {
        JsonNode payload = mapper.readTree(body);
        JsonNode attributes = payload.path("data").path("attributes");
        String eventId = payload.path("data").path("id").asText();
        if (eventId.isBlank() || processed.existsByProviderEventId(eventId)) return;
        if ("checkout_session.payment.paid".equals(attributes.path("type").asText())) {
            JsonNode session = attributes.path("data");
            JsonNode sessionAttributes = session.path("attributes");
            String orderNumber = sessionAttributes.path("reference_number").asText();
            String sessionId = session.path("id").asText();
            String providerPaymentId = "";
            for (JsonNode payment : sessionAttributes.path("payments")) {
                if ("paid".equals(payment.path("attributes").path("status").asText())) {
                    providerPaymentId = payment.path("id").asText(); break;
                }
            }
            if (!orderNumber.isBlank() && !sessionId.isBlank()) orders.confirmProviderPayment(orderNumber, sessionId, providerPaymentId);
        }
        processed.save(new ProcessedWebhookEvent(eventId, Instant.now(clock)));
    }
}
