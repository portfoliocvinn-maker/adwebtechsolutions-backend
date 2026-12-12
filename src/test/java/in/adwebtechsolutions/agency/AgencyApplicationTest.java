package in.adwebtechsolutions.agency;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc
class AgencyApplicationTest {
@Autowired MockMvc mvc;
@Test void health() throws Exception {mvc.perform(get("/api/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));}
@Test void rejectsEmpty() throws Exception {mvc.perform(post("/api/enquiries").contentType("application/json").content("{}")).andExpect(status().isBadRequest());}
@Test void savesEnquiry() throws Exception {mvc.perform(post("/api/enquiries").contentType("application/json").content("{\"name\":\"Test\",\"email\":\"test@example.com\",\"businessName\":\"Test business\",\"message\":\"Website\"}")).andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNumber());}
}