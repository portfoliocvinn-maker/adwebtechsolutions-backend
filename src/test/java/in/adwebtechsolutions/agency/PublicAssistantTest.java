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
  // Explicitly empty industry sections mean the owner chose not to publish them.
  ((com.fasterxml.jackson.databind.node.ObjectNode)published).putArray("industryPackages");
  var corpus=PublicAssistantController.corpus(published);
  var sources=PublicAssistantController.retrieve("What is the website package price?",corpus);
  assertFalse(corpus.stream().anyMatch(s->s.text().contains("2,999")));
  assertFalse(corpus.stream().anyMatch(s->s.title().equals("Starting prices")));
  assertTrue(sources.stream().anyMatch(s->s.text().contains("7,500")));
  assertFalse(sources.stream().anyMatch(s->s.text().contains("2,999")));
  assertFalse(sources.stream().anyMatch(s->s.text().contains("Not needed")));
 }
 @Test void unknownQuestionDoesNotInventAnswer(){
  assertTrue(PublicAssistantController.retrieve("Quantum entanglement",PublicAssistantController.corpus(null)).isEmpty());
 }
 @Test void legacySnapshotsReceiveIndustryDefaultsWithoutReplacingPublishedPlans()throws Exception{
  var published=new ObjectMapper().readTree("{\"plans\":[{\"name\":\"Business\",\"price\":\"7,500\",\"desc\":\"Website package\",\"items\":[]}],\"services\":[],\"demos\":[],\"projects\":[],\"testimonials\":[]}");
  var corpus=PublicAssistantController.corpus(published);
  assertTrue(corpus.stream().anyMatch(s->s.title().equals("Business package")&&s.text().contains("7,500")));
  assertTrue(corpus.stream().anyMatch(s->s.title().equals("Local business websites")&&s.text().contains("2,999")));
  assertFalse(corpus.stream().anyMatch(s->s.title().equals("Starting prices")));
 }
 @Test void publishedIndustryPackagesReplaceIndustryDefaults()throws Exception{
  var published=new ObjectMapper().readTree("{\"plans\":[],\"services\":[],\"demos\":[],\"projects\":[],\"testimonials\":[],\"industryPackages\":[{\"slug\":\"restaurant\",\"name\":\"Restaurant website\",\"price\":\"12,500\",\"desc\":\"Direct ordering\",\"items\":[\"Menu\"]}],\"liveDemos\":[]}");
  var corpus=PublicAssistantController.corpus(published);
  assertTrue(corpus.stream().anyMatch(s->s.title().equals("Restaurant website")&&s.text().contains("12,500")));
  assertFalse(corpus.stream().anyMatch(s->s.text().contains("9,999")||s.text().contains("2,999")));
  assertFalse(corpus.stream().anyMatch(s->s.title().equals("Omi Cleaners (concept)")));
 }
}
