package ph.kapengbarako.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ph.kapengbarako.repository.ProcessedWebhookRepository;
import ph.kapengbarako.entity.ProcessedWebhookEvent;

@ExtendWith(MockitoExtension.class)
class PayMongoWebhookServiceTest {
    @Mock ProcessedWebhookRepository processed;
    @Mock OrderService orders;

    @Test void acceptsOnlyAValidFreshPayMongoSignature() throws Exception {
        String secret = "whsec_test_secret";
        var service = new PayMongoWebhookService(secret, new ObjectMapper(), processed, orders, Clock.systemUTC());
        String body = "{\"data\":{\"id\":\"evt_test\",\"attributes\":{\"livemode\":false}}}";
        String timestamp = Long.toString(Instant.now().getEpochSecond());
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String signature = java.util.HexFormat.of().formatHex(mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8)));

        assertTrue(service.verify(body.getBytes(StandardCharsets.UTF_8), "t=" + timestamp + ",te=" + signature + ",li="));
        assertFalse(service.verify((body + " ").getBytes(StandardCharsets.UTF_8), "t=" + timestamp + ",te=" + signature + ",li="));
    }

    @Test void paidCheckoutEventConfirmsTheMatchingOrder() throws Exception {
        when(processed.existsByProviderEventId("evt_1")).thenReturn(false);
        var service = new PayMongoWebhookService("secret", new ObjectMapper(), processed, orders, Clock.systemUTC());
        String body = """
            {"data":{"id":"evt_1","attributes":{"type":"checkout_session.payment.paid","data":{"id":"cs_1","attributes":{"reference_number":"KB-1","payments":[{"id":"pay_1","attributes":{"status":"paid"}}]}}}}}
            """;

        service.process(body.getBytes(StandardCharsets.UTF_8));

        verify(orders).confirmProviderPayment("KB-1", "cs_1", "pay_1");
    }
}
