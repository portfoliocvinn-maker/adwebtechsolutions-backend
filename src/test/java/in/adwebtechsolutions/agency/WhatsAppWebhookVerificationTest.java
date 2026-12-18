package in.adwebtechsolutions.agency;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "WHATSAPP_VERIFY_TOKEN=test-fixture-only")
@AutoConfigureMockMvc
class WhatsAppWebhookVerificationTest {
    private static final String ENDPOINT = "/api/webhooks/whatsapp";
    @Autowired MockMvc mvc;

    @Test void returnsExactChallengeOnlyForCorrectToken() throws Exception {
        mvc.perform(get(ENDPOINT).param("hub.mode", "subscribe")
                .param("hub.verify_token", "test-fixture-only").param("hub.challenge", "123456"))
                .andExpect(status().isOk()).andExpect(content().string("123456"))
                .andExpect(content().contentTypeCompatibleWith("text/plain"))
                .andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(ENDPOINT).param("hub.mode", "subscribe")
                .param("hub.verify_token", "wrong").param("hub.challenge", "123456"))
                .andExpect(status().isForbidden());
        mvc.perform(get(ENDPOINT).param("hub.mode", "other")
                .param("hub.verify_token", "test-fixture-only").param("hub.challenge", "123456"))
                .andExpect(status().isForbidden());
        mvc.perform(get(ENDPOINT).param("hub.mode", "subscribe").param("hub.challenge", "123456"))
                .andExpect(status().isForbidden());
        mvc.perform(get(ENDPOINT).param("hub.mode", "subscribe")
                .param("hub.verify_token", "test-fixture-only"))
                .andExpect(status().isBadRequest());
    }

    @Test void doesNotExposeUnsignedEventIngestion() throws Exception {
        mvc.perform(post(ENDPOINT).contentType("application/json").content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test void failsClosedWhenNoTokenConfigured() {
        var controller = new WhatsAppWebhookController("");
        org.junit.jupiter.api.Assertions.assertEquals(503, controller.verify("subscribe", "", "123").getStatusCode().value());
    }
}
