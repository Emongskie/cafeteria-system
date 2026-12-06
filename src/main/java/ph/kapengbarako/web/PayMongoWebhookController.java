package ph.kapengbarako.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;
import ph.kapengbarako.service.PayMongoWebhookService;

@RestController
@RequestMapping("/api/webhooks")
public class PayMongoWebhookController {
    private final PayMongoWebhookService webhooks;
    public PayMongoWebhookController(PayMongoWebhookService webhooks) { this.webhooks = webhooks; }

    @PostMapping(value="/paymongo", consumes="application/json")
    public ResponseEntity<?> paymongo(@RequestBody byte[] rawBody,
                                      @RequestHeader(value="Paymongo-Signature", required=false) String signature) throws Exception {
        if (!webhooks.verify(rawBody, signature)) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("received", false));
        webhooks.process(rawBody);
        return ResponseEntity.ok(Map.of("received", true));
    }
}
