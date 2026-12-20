package in.adwebtechsolutions.agency;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class SiteContentTest {
 @Autowired MockMvc mvc;
 @Autowired ObjectMapper mapper;
 @Autowired JdbcTemplate jdbc;
 @Autowired SiteContentController controller;
 @Test void publicReadsAndPrivateWrites() throws Exception{
  jdbc.update("DELETE FROM site_content");
  mvc.perform(get("/api/content")).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
  mvc.perform(get("/api/admin/content")).andExpect(status().isUnauthorized());
  mvc.perform(post("/api/admin/content").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
  var content=mapper.readTree("{\"services\":[],\"plans\":[],\"demos\":[],\"projects\":[],\"testimonials\":[]}");
  var saved=controller.publish(new SiteContentController.Publish(0L,content)).getBody();
  assertEquals(1L,saved.version());
  mvc.perform(get("/api/content")).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1)).andExpect(jsonPath("$.content.projects").isArray());
  var updated=content.deepCopy();
  controller.publish(new SiteContentController.Publish(1L,updated));
  assertEquals(409,assertThrows(ResponseStatusException.class,()->controller.publish(new SiteContentController.Publish(1L,content))).getStatusCode().value());
 }
 @Test void rejectsUnsafeUrlsAndInvalidShapes() throws Exception{
  var unsafe=mapper.readTree("{\"services\":[],\"plans\":[],\"demos\":[],\"projects\":[{\"slug\":\"sample\",\"name\":\"Sample\",\"domain\":\"example.com\",\"theme\":\"generic\",\"alt\":\"Example\",\"image\":\"javascript:alert(1)\"}],\"testimonials\":[]}");
  assertEquals(400,assertThrows(ResponseStatusException.class,()->controller.validate(unsafe)).getStatusCode().value());
  assertEquals(400,assertThrows(ResponseStatusException.class,()->controller.validate(mapper.createObjectNode())).getStatusCode().value());
 }
 @Test void acceptsIndustryFieldsAndRejectsUnsafeDemoLinks() throws Exception {
  var legacy=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree("{\"services\":[],\"plans\":[],\"demos\":[],\"projects\":[],\"testimonials\":[]}");
  assertDoesNotThrow(()->controller.validate(legacy));
  legacy.set("industryPackages",mapper.readTree("[{\"slug\":\"restaurant\",\"name\":\"Restaurant websites\",\"price\":\"9,999\",\"desc\":\"Digital menu\",\"items\":[\"Cart\"]}]"));
  legacy.set("liveDemos",mapper.readTree("[{\"slug\":\"demo\",\"name\":\"Demo\",\"category\":\"Food\",\"text\":\"Concept\",\"url\":\"https://example.com/\",\"alt\":\"Preview\",\"image\":\"\"}]"));
  assertDoesNotThrow(()->controller.validate(legacy));
  ((com.fasterxml.jackson.databind.node.ObjectNode)legacy.path("liveDemos").get(0)).put("url","javascript:alert(1)");
  assertEquals(400,assertThrows(ResponseStatusException.class,()->controller.validate(legacy)).getStatusCode().value());
 }
 @Test void projectCategoriesAreOptionalAndValidated() throws Exception {
  var content=(com.fasterxml.jackson.databind.node.ObjectNode)mapper.readTree("{\"services\":[],\"plans\":[],\"demos\":[],\"projects\":[{\"slug\":\"sample\",\"name\":\"Sample\",\"domain\":\"example.com\",\"theme\":\"generic\",\"alt\":\"Example\",\"image\":\"\"}],\"testimonials\":[]}");
  var project=(com.fasterxml.jackson.databind.node.ObjectNode)content.path("projects").get(0);
  assertDoesNotThrow(()->controller.validate(content));
  for(String category:java.util.List.of("business","personal","other")){
   project.put("category",category);
   assertDoesNotThrow(()->controller.validate(content));
  }
  project.put("category","unknown");
  assertEquals(400,assertThrows(ResponseStatusException.class,()->controller.validate(content)).getStatusCode().value());
 }
}
