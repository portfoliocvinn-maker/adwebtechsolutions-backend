package in.adwebtechsolutions.agency;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Meta callback ownership verification; event ingestion is not enabled yet. */
@RestController
public class WhatsAppWebhookController {
    private final String verifyToken;

    public WhatsAppWebhookController(@Value("${WHATSAPP_VERIFY_TOKEN:}") String verifyToken) {
        this.verifyToken = verifyToken;
    }

    @GetMapping(value = "/api/webhooks/whatsapp", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> verify(
            @RequestParam(name = "hub.mode", required = false) String mode,
            @RequestParam(name = "hub.verify_token", required = false) String token,
            @RequestParam(name = "hub.challenge", required = false) String challenge) {
        if (verifyToken.isBlank()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .cacheControl(CacheControl.noStore()).build();
        }
        if (!"subscribe".equals(mode) || token == null ||
                !MessageDigest.isEqual(verifyToken.getBytes(StandardCharsets.UTF_8),
                    token.getBytes(StandardCharsets.UTF_8))) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .cacheControl(CacheControl.noStore()).build();
        }
        if (challenge == null || challenge.isBlank() || challenge.length() > 512) {
            return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).build();
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(challenge);
    }
}
