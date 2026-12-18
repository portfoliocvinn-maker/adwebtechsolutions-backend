package in.adwebtechsolutions.agency;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest(properties={"app.frontend-origin=http://localhost:5173, https://adwebtechsolutions.in, https://www.adwebtechsolutions.in","ADMIN_USERNAME=test-owner","ADMIN_EMAIL=owner@example.test","ADMIN_PASSWORD=example-test-only-password","ADMIN_JWT_SECRET=ZGV2ZWxvcG1lbnQtdGVzdC1rZXktbm90LWZvci1wcm9kdWN0aW9u"})
@AutoConfigureMockMvc
class AdminSecurityTest{
 @Autowired MockMvc mvc;
 @Autowired ObjectMapper mapper;
 private String login(String identifier) throws Exception{
  var response=mvc.perform(post("/api/admin/login").contentType("application/json").content(mapper.writeValueAsString(java.util.Map.of("identifier",identifier,"password","example-test-only-password"))))
   .andExpect(status().isOk()).andExpect(jsonPath("$.token").isString()).andReturn().getResponse();
  return mapper.readTree(response.getContentAsString()).get("token").asText();
 }
 @Test void rejectsAnonymousAndInvalidTokens() throws Exception{
  mvc.perform(get("/api/admin/enquiries")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/admin/enquiries").header("Authorization","Bearer bad-token")).andExpect(status().isUnauthorized());
 }
 @Test void acceptsUsernameAndEmail() throws Exception{
  for(String identifier:new String[]{"test-owner","owner@example.test"}){
   String token=login(identifier);
   mvc.perform(get("/api/admin/enquiries").header("Authorization","Bearer "+token)).andExpect(status().isOk()).andExpect(jsonPath("$.items").isArray());
  }
 }
 @Test void rejectsWrongCredentials() throws Exception{
  mvc.perform(post("/api/admin/login").contentType("application/json").content("{\"identifier\":\"test-owner\",\"password\":\"wrong-password\"}")).andExpect(status().isUnauthorized());
 }
 @Test void permitsCorsAuthorizationHeaderForEachConfiguredOrigin() throws Exception{
  for(String origin:new String[]{"http://localhost:5173","https://adwebtechsolutions.in","https://www.adwebtechsolutions.in"}){
   mvc.perform(options("/api/admin/enquiries").header("Origin",origin).header("Access-Control-Request-Method","GET").header("Access-Control-Request-Headers","Authorization"))
    .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin",origin));
  }
 }
 @Test void rejectsUnlistedCorsOrigin() throws Exception{
  mvc.perform(options("/api/admin/enquiries").header("Origin","https://untrusted.example").header("Access-Control-Request-Method","GET").header("Access-Control-Request-Headers","Authorization"))
   .andExpect(status().isForbidden()).andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
 }
}