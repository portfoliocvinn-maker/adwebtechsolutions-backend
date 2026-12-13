package in.adwebtechsolutions.agency;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties={"ADMIN_USERNAME=crm-test-owner","ADMIN_EMAIL=crm@example.test","ADMIN_PASSWORD=example-test-only-password","ADMIN_JWT_SECRET=ZGV2ZWxvcG1lbnQtdGVzdC1rZXktbm90LWZvci1wcm9kdWN0aW9u"})
@AutoConfigureMockMvc
class OwnerCrmTest {
 @Autowired MockMvc mvc;
 @Autowired ObjectMapper mapper;
 @Test void managesLeadAndProtectsNotes() throws Exception{
  String token=mapper.readTree(mvc.perform(post("/api/admin/login").contentType("application/json").content("{\"identifier\":\"crm-test-owner\",\"password\":\"example-test-only-password\"}")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();
  String auth="Bearer "+token;
  long id=mapper.readTree(mvc.perform(post("/api/enquiries").contentType("application/json").content("{\"name\":\"CRM Test\",\"email\":\"crm-lead@example.test\",\"businessName\":\"Unique CRM Gym\",\"message\":\"Website\"}")).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asLong();
  String path="/api/admin/enquiries/"+id+"/lead";
  String body="{\"status\":\"CONTACTED\",\"notes\":\"Private call notes\",\"followUpDate\":\"2027-01-02\"}";
  mvc.perform(post(path).contentType("application/json").content(body)).andExpect(status().isUnauthorized());
  mvc.perform(post(path).header("Authorization",auth).contentType("application/json").content(body)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONTACTED"));
  mvc.perform(get("/api/admin/enquiries").header("Authorization",auth).param("q","unique crm gym").param("status","CONTACTED")).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].notes").value("Private call notes")).andExpect(jsonPath("$.items[0].followUpDate").value("2027-01-02"));
  mvc.perform(get("/api/admin/overview")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/admin/overview").header("Authorization",auth)).andExpect(status().isOk()).andExpect(jsonPath("$.counts.CONTACTED").isNumber());
  mvc.perform(post(path).header("Authorization",auth).contentType("application/json").content("{}")).andExpect(status().isBadRequest());
 }
}
