package in.adwebtechsolutions.agency;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import java.util.LinkedHashMap;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"ADMIN_USERNAME=lead-test-owner","ADMIN_EMAIL=lead-owner@example.test","ADMIN_PASSWORD=example-test-only-password","ADMIN_JWT_SECRET=ZGV2ZWxvcG1lbnQtdGVzdC1rZXktbm90LWZvci1wcm9kdWN0aW9u"})
@AutoConfigureMockMvc
class StructuredLeadTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired EnquiryRepository repository;

    private Map<String,Object> request() {
        return new LinkedHashMap<>(Map.of("name","Lead Test","email","lead@example.test","businessName","Test Studio","message","A website project"));
    }

    @Test void savesStructuredDetailsAndMakesThemAvailableOnlyToAdmin() throws Exception {
        var body=request();
        body.putAll(Map.of("phone","+919876543210","preferredContact","PHONE","businessCategory","FITNESS","projectType","NEW_WEBSITE","budgetRange","FROM_5000_TO_10000","leadSource","REFERRAL"));
        var response=mvc.perform(post("/api/enquiries").contentType("application/json").content(mapper.writeValueAsString(body)))
            .andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNumber()).andExpect(jsonPath("$.phone").doesNotExist()).andReturn();
        long id=mapper.readTree(response.getResponse().getContentAsString()).get("id").asLong();
        var lead=repository.findById(id).orElseThrow();
        assertEquals("+919876543210",lead.getPhone());
        assertEquals("REFERRAL",lead.getLeadSource());
        mvc.perform(get("/api/admin/enquiries/new-count")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/enquiries")).andExpect(status().isUnauthorized());
        var login=mvc.perform(post("/api/admin/login").contentType("application/json").content(mapper.writeValueAsString(Map.of("identifier","lead-test-owner","password","example-test-only-password"))))
            .andExpect(status().isOk()).andReturn();
        String token="Bearer "+mapper.readTree(login.getResponse().getContentAsString()).get("token").asText();
        mvc.perform(get("/api/admin/enquiries").param("q","9876543210").param("source","REFERRAL").header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].phone").value("+919876543210"))
            .andExpect(jsonPath("$.items[0].preferredContact").value("PHONE"))
            .andExpect(jsonPath("$.items[0].businessCategory").value("FITNESS"))
            .andExpect(jsonPath("$.items[0].projectType").value("NEW_WEBSITE"))
            .andExpect(jsonPath("$.items[0].budgetRange").value("FROM_5000_TO_10000"))
            .andExpect(jsonPath("$.items[0].leadSource").value("REFERRAL"));
        mvc.perform(get("/api/admin/enquiries").param("q","9876543210").param("source","SEARCH").header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mvc.perform(get("/api/admin/enquiries/new-count").header("Authorization",token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.count").isNumber());
    }

    @Test void rejectsInvalidStructuredFieldsWithoutSaving() throws Exception {
        long before=repository.count();
        var body=request();
        body.put("preferredContact","PHONE");
        mvc.perform(post("/api/enquiries").contentType("application/json").content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
        body.put("phone","invalid");
        mvc.perform(post("/api/enquiries").contentType("application/json").content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
        body.put("phone","9876543210");
        body.put("leadSource","arbitrary");
        mvc.perform(post("/api/enquiries").contentType("application/json").content(mapper.writeValueAsString(body))).andExpect(status().isBadRequest());
        assertEquals(before,repository.count());
    }
}
