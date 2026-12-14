package in.adwebtechsolutions.agency;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc
class AiStudioTest {
 @Autowired MockMvc mvc;
 @Test void privateRoutes() throws Exception {
  mvc.perform(get("/api/admin/ai/status")).andExpect(status().isUnauthorized());
  mvc.perform(post("/api/admin/ai/draft").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
 }
 @Test void unavailableWithoutConfiguration(){
  var ai=new AiStudioController(new ObjectMapper(),"","");
  assertFalse(ai.status().getBody().get("configured"));
  var draft=new AiStudioController.Draft(AiStudioController.Task.OUTREACH,"Example","Draft a message","English");
  assertEquals(503,assertThrows(ResponseStatusException.class,()->ai.generate(draft)).getStatusCode().value());
 }
 @Test void parsesOnlyCompletedText()throws Exception{
  var mapper=new ObjectMapper();
  assertEquals("Example draft",AiStudioController.extract(mapper.readTree("{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"Example draft\"}]}]}")));
  assertThrows(ResponseStatusException.class,()->AiStudioController.extract(mapper.readTree("{\"status\":\"incomplete\",\"output\":[]}")));
  assertThrows(ResponseStatusException.class,()->AiStudioController.extract(mapper.readTree("{\"status\":\"completed\",\"output\":[]}")));
 }
}
