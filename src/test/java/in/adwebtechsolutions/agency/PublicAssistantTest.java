package in.adwebtechsolutions.agency;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc
class PublicAssistantTest {
 @Autowired MockMvc mvc;
 @Test void publicKnowledgeAndProtectedAdmin()throws Exception{
  mvc.perform(get("/api/assistant/status")).andExpect(status().isOk()).andExpect(jsonPath("$.aiAvailable").isBoolean());
  mvc.perform(post("/api/assistant").contentType("application/json").content("{\"question\":\"What are your website prices?\",\"allowAi\":false}")).andExpect(status().isOk()).andExpect(jsonPath("$.mode").value("knowledge")).andExpect(jsonPath("$.sources").isArray());
  mvc.perform(post("/api/assistant").contentType("application/json").content("{\"question\":\"\"}")).andExpect(status().isBadRequest());
  mvc.perform(get("/api/admin/ai/status")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/admin/billing/summary")).andExpect(status().isUnauthorized());
 }
 @Test void usesPublishedPricesInsteadOfDefaults()throws Exception{
  var mapper=new ObjectMapper();
  var published=mapper.readTree("{\"plans\":[{\"name\":\"Business\",\"price\":\"7,500\",\"desc\":\"Website package\",\"items\":[\"Responsive website\"]}],\"services\":[],\"demos\":[],\"projects\":[],\"testimonials\":[{\"quote\":\"Not needed for assistance\"}]}");
  var sources=PublicAssistantController.retrieve("What is the website package price?",PublicAssistantController.corpus(published));
  assertTrue(sources.stream().anyMatch(s->s.text().contains("7,500")));
  assertFalse(sources.stream().anyMatch(s->s.text().contains("2,999")));
  assertFalse(sources.stream().anyMatch(s->s.text().contains("Not needed")));
 }
 @Test void unknownQuestionDoesNotInventAnswer(){
  assertTrue(PublicAssistantController.retrieve("Quantum entanglement",PublicAssistantController.corpus(null)).isEmpty());
 }
}
