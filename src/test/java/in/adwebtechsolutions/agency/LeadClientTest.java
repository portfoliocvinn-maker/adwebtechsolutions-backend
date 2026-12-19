package in.adwebtechsolutions.agency;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties={"ADMIN_USERNAME=handoff-test-owner","ADMIN_EMAIL=handoff-owner@example.test","ADMIN_PASSWORD=test-only-example-password","ADMIN_JWT_SECRET=ZGV2ZWxvcG1lbnQtdGVzdC1rZXktbm90LWZvci1wcm9kdWN0aW9u"})
@AutoConfigureMockMvc
class LeadClientTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired ClientProjectController clients;

    private String email() { return UUID.randomUUID()+"@example.test"; }
    private long enquiry(String email) throws Exception {
        var result = mvc.perform(post("/api/enquiries").contentType("application/json")
            .content(mapper.writeValueAsString(Map.of("name","Contact","businessName","Test business","email",email,"message","Website request"))))
            .andExpect(status().isCreated()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
    private String token() throws Exception {
        var result=mvc.perform(post("/api/admin/login").contentType("application/json")
            .content(mapper.writeValueAsString(Map.of("identifier","handoff-test-owner","password","test-only-example-password"))))
            .andExpect(status().isOk()).andReturn();
        return "Bearer "+mapper.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }
    private String path(long id) { return "/api/admin/enquiries/"+id+"/client-link"; }
    private long count(String email) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM clients WHERE LOWER(email)=LOWER(?)",Long.class,email);
    }

    @Test void ownerCanCreateAndRetryWithoutDuplicateOrStageChange() throws Exception {
        String email=email(), token=token();
        long id=enquiry(email);
        String path=path(id);
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(post(path).contentType("application/json").content("{\"createNew\":true}")).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("$.matches").isEmpty());
        var first=mvc.perform(post(path).header("Authorization",token).contentType("application/json").content("{\"createNew\":true}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email)).andReturn();
        long clientId=mapper.readTree(first.getResponse().getContentAsString()).get("id").asLong();
        mvc.perform(post(path).header("Authorization",token).contentType("application/json").content("{\"createNew\":true}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(clientId));
        mvc.perform(get(path).header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("$.linked.id").value(clientId));
        assertEquals(1L,count(email));
        assertEquals("NEW",jdbc.queryForObject("SELECT status FROM enquiries WHERE id=?",String.class,id));
    }

    @Test void existingEmailRequiresExplicitMatchingClient() throws Exception {
        String email=email(), token=token();
        long id=enquiry(email);
        long client=clients.createClient(new ClientProjectController.ClientInput("Existing business","Existing contact",email.toUpperCase(java.util.Locale.ROOT),"","")).get("id");
        long other=clients.createClient(new ClientProjectController.ClientInput("Other business","Other contact",email(),"","")).get("id");
        String path=path(id);
        mvc.perform(get(path).header("Authorization",token)).andExpect(status().isOk()).andExpect(jsonPath("$.matches[0].id").value(client));
        mvc.perform(post(path).header("Authorization",token).contentType("application/json").content("{\"createNew\":true}")).andExpect(status().isConflict());
        mvc.perform(post(path).header("Authorization",token).contentType("application/json").content("{\"clientId\":"+other+"}")).andExpect(status().isBadRequest());
        mvc.perform(post(path).header("Authorization",token).contentType("application/json").content("{}")).andExpect(status().isBadRequest());
        mvc.perform(post(path).header("Authorization",token).contentType("application/json").content("{\"clientId\":"+client+"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(client));
        mvc.perform(post(path).header("Authorization",token).contentType("application/json").content("{\"clientId\":"+other+"}")).andExpect(status().isConflict());
        assertEquals(1L,count(email));
        mvc.perform(get(path(Long.MAX_VALUE)).header("Authorization",token)).andExpect(status().isNotFound());
    }
}
