package in.adwebtechsolutions.agency;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
@SpringBootTest @AutoConfigureMockMvc @Transactional
class CustomerPortalTest {
 @Autowired CustomerPortalController portal;
 @Autowired ClientProjectController clients;
 @Autowired BillingController billing;
 @Autowired MockMvc mvc;
 @Test void accountIsolationAndRevocation()throws Exception{
  String email="portal-"+UUID.randomUUID()+"@example.test";
  long a=clients.createClient(new ClientProjectController.ClientInput("Portal A","Contact A",email,"","PRIVATE CRM NOTE")).get("id");
  long b=clients.createClient(new ClientProjectController.ClientInput("Portal B","Contact B","b@example.test","","")).get("id");
  long pa=clients.createProject(new ClientProjectController.ProjectInput(a,"A project","PRIVATE REQUIREMENTS",BigDecimal.ZERO,null,ClientProjectController.Stage.PLANNED,10)).get("id");
  long pb=clients.createProject(new ClientProjectController.ProjectInput(b,"B project","",BigDecimal.ZERO,null,ClientProjectController.Stage.PLANNED,20)).get("id");
  String code=(String)portal.invite(a,new CustomerPortalController.Invite(email)).getBody().get("code");
  String pass=UUID.randomUUID().toString();
  portal.activate(new CustomerPortalController.Activate(code,pass));
  assertThrows(ResponseStatusException.class,()->portal.activate(new CustomerPortalController.Activate(code,pass)));
  String token=(String)portal.login(new CustomerPortalController.Login(email,pass)).getBody().get("token");
  String auth="Bearer "+token;
  portal.publishUpdate(pa,new CustomerPortalController.Update("Public A update","https://example.com/preview"));
  portal.publishUpdate(pb,new CustomerPortalController.Update("Public B update",""));
  mvc.perform(get("/api/customer/projects").header("Authorization",auth)).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].id").value(pa)).andExpect(jsonPath("$.items[0].requirements").doesNotExist());
  mvc.perform(get("/api/customer/projects/"+pa+"/updates").header("Authorization",auth)).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].message").value("Public A update"));
  mvc.perform(get("/api/customer/projects/"+pb+"/updates").header("Authorization",auth)).andExpect(status().isNotFound());
  mvc.perform(get("/api/customer/profile").header("Authorization",auth)).andExpect(status().isOk()).andExpect(jsonPath("$.notes").doesNotExist());
  mvc.perform(get("/api/admin/overview").header("Authorization",auth)).andExpect(status().isForbidden());
  mvc.perform(get("/api/customer/projects")).andExpect(status().isUnauthorized());
  var line=List.of(new BillingController.Line("Website",1,new BigDecimal("1000.00")));
  for(long owner:new long[]{a,b}){
   var input=new BillingController.Input(owner,null,"Portal quote",LocalDate.of(2025,1,1),null,"Issuer",line,BillingController.DiscountMode.FIXED,BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO,"Customer terms",null);
   long doc=((Number)billing.create(BillingController.Kind.QUOTE,input).get("id")).longValue();
   billing.transition(doc,new BillingController.Transition(BillingController.State.ISSUED,0L));
   billing.create(BillingController.Kind.QUOTE,input);
  }
  mvc.perform(get("/api/customer/documents").param("kind","QUOTE").header("Authorization",auth)).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].status").value("ISSUED")).andExpect(jsonPath("$.items[0].clientId").doesNotExist());
  portal.disable(a);
  mvc.perform(get("/api/customer/profile").header("Authorization",auth)).andExpect(status().isUnauthorized());
  assertThrows(ResponseStatusException.class,()->portal.login(new CustomerPortalController.Login(email,pass)));
 }
}
