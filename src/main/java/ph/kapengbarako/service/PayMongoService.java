package ph.kapengbarako.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import ph.kapengbarako.entity.ShopOrder;

@Service
public class PayMongoService {
    private final RestClient client;
    private final ObjectMapper mapper;
    private final String secretKey;
    private final String baseUrl;
    private final String webhookSecret;

    public PayMongoService(RestClient.Builder builder, ObjectMapper mapper,
                           @Value("${app.paymongo.secret-key:}") String secretKey,
                           @Value("${app.paymongo.webhook-secret:}") String webhookSecret,
                           @Value("${app.public-base-url:http://localhost:8080}") String baseUrl) {
        this.client = builder.baseUrl("https://api.paymongo.com").build();
        this.mapper = mapper; this.secretKey = secretKey; this.baseUrl = baseUrl.replaceAll("/$", "");
        this.webhookSecret = webhookSecret;
    }

    public boolean configured() { return secretKey != null && !secretKey.isBlank() && webhookSecret != null && !webhookSecret.isBlank(); }

    public Checkout createCheckout(ShopOrder order, String method) {
        if (!configured()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
            "Online payments need PAYMONGO_SECRET_KEY and PAYMONGO_WEBHOOK_SECRET before orders can be accepted.");
        try {
            String accepted = switch (method) {
                case "CARD" -> "card";
                case "GCASH" -> "gcash";
                case "MAYA" -> "paymaya";
                default -> throw new IllegalArgumentException("Unsupported online payment method");
            };
            var lines = order.getItems().stream().map(item -> mapper.createObjectNode()
                .put("name", item.getProductName()).put("amount", item.getUnitPrice().movePointRight(2).intValueExact())
                .put("currency", "PHP").put("quantity", item.getQuantity())).toList();
            var attributes = mapper.createObjectNode();
            attributes.set("line_items", mapper.valueToTree(lines));
            attributes.set("payment_method_types", mapper.valueToTree(List.of(accepted)));
            attributes.put("success_url", baseUrl + "/?payment=return&order=" + order.getOrderNumber());
            attributes.put("cancel_url", baseUrl + "/?payment=cancel&order=" + order.getOrderNumber());
            attributes.put("reference_number", order.getOrderNumber());
            attributes.set("metadata", mapper.createObjectNode().put("order_number", order.getOrderNumber()));
            var body = mapper.createObjectNode().set("data", mapper.createObjectNode().set("attributes", attributes));
            String basic = Base64.getEncoder().encodeToString((secretKey + ":").getBytes(StandardCharsets.UTF_8));
            JsonNode response = client.post().uri("/v2/checkout_sessions")
                .header(HttpHeaders.AUTHORIZATION, "Basic " + basic)
                .contentType(MediaType.APPLICATION_JSON).body(body).retrieve().body(JsonNode.class);
            JsonNode data = response == null ? null : response.path("data");
            String sessionId = data == null ? "" : data.path("id").asText();
            String checkoutUrl = data == null ? "" : data.path("attributes").path("checkout_url").asText();
            if (sessionId.isBlank() || checkoutUrl.isBlank()) throw new IllegalStateException("PayMongo returned no checkout URL");
            return new Checkout(sessionId, checkoutUrl);
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "PayMongo could not start checkout. No payment was recorded as successful.", e);
        }
    }

    public record Checkout(String sessionId, String checkoutUrl) {}
}
