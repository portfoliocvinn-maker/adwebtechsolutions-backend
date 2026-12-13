package in.adwebtechsolutions.agency;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc
class ClientProjectTest {
 @Autowired MockMvc mvc;
 @Test void requiresAdmin() throws Exception {
  mvc.perform(get("/api/admin/clients")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/admin/projects")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/admin/project-summary")).andExpect(status().isUnauthorized());
  mvc.perform(post("/api/admin/clients").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
 }
}
