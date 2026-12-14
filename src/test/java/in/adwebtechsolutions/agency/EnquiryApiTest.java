package in.adwebtechsolutions.agency;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
@SpringBootTest @AutoConfigureMockMvc
class EnquiryApiTest {
 @Autowired MockMvc mvc;
 @Autowired EnquiryRepository repository;
 @Test void persistsValidRequest() throws Exception {
  long before=repository.count();
  mvc.perform(post("/api/enquiries").contentType("application/json").content("{\"name\":\"Test\",\"email\":\"test@example.com\",\"businessName\":\"Gym\",\"message\":\"Interested in: Professional\\nWebsite\"}")).andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNumber());
  assertEquals(before+1,repository.count());
 }
 @Test void rejectsInvalidEmailWithoutSaving() throws Exception {
  long before=repository.count();
  mvc.perform(post("/api/enquiries").contentType("application/json").content("{\"name\":\"Test\",\"email\":\"not-an-email\",\"businessName\":\"Gym\",\"message\":\"Website\"}")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fields.email").exists());
  assertEquals(before,repository.count());
 }
 @Test void rejectsMalformedJson() throws Exception {
  mvc.perform(post("/api/enquiries").contentType("application/json").content("{")).andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").value("Invalid request body."));
 }
 @Test void permitsConfiguredFrontend() throws Exception {
  mvc.perform(options("/api/enquiries").header("Origin","http://localhost:5173").header("Access-Control-Request-Method","POST").header("Access-Control-Request-Headers","Content-Type")).andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin","http://localhost:5173"));
 }
 @Test void doesNotExposePublicEnquiryListing() throws Exception {
  mvc.perform(get("/api/enquiries")).andExpect(status().isMethodNotAllowed());
 }
 @Test void rejectsOversizedPublicBodyWithCors() throws Exception {
  mvc.perform(post("/api/enquiries").header("Origin","http://localhost:5173").contentType("application/json").content(new byte[PublicRequestGuard.MAX_BODY+1]))
   .andExpect(status().is(413)).andExpect(header().string("Access-Control-Allow-Origin","http://localhost:5173"));
 }
 @Test void rejectsUnapprovedOrigin() throws Exception {
  mvc.perform(options("/api/enquiries").header("Origin","https://unapproved.example").header("Access-Control-Request-Method","POST")).andExpect(status().isForbidden());
 }
}
