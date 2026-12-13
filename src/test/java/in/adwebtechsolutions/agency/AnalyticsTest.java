package in.adwebtechsolutions.agency;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
@SpringBootTest @AutoConfigureMockMvc @Transactional
class AnalyticsTest {
 @Autowired AnalyticsController analytics;
 @Autowired BillingController billing;
 @Autowired ClientProjectController clients;
 @Autowired JdbcTemplate jdbc;
 @Autowired MockMvc mvc;
 @Test void protectedAndBounded() throws Exception {
  mvc.perform(get("/api/admin/analytics")).andExpect(status().isUnauthorized());
  assertEquals(400,assertThrows(ResponseStatusException.class,()->analytics.report(4)).getStatusCode().value());
 }
 @Test void reportsCashSeparatelyAndExcludesSettledInvoices(){
  LocalDate today=LocalDate.of(2025,12,13);
  var before=analytics.build(3,today);
  long client=clients.createClient(new ClientProjectController.ClientInput("Analytics Gym","Owner","owner@example.test","","")).get("id");
  var input=new BillingController.Input(client,null,"Analytics website",today.minusDays(10),today.minusDays(1),"ADWebTechSolutions",
    List.of(new BillingController.Line("Website",1,new BigDecimal("5000.00"))),BillingController.DiscountMode.FIXED,
    BigDecimal.ZERO,BigDecimal.ZERO,BigDecimal.ZERO,"",null);
  long id=((Number)billing.create(BillingController.Kind.INVOICE,input).get("id")).longValue();
  billing.transition(id,new BillingController.Transition(BillingController.State.ISSUED,0L));
  billing.record(id,new BillingController.PaymentInput(UUID.randomUUID(),new BigDecimal("2000.00"),today.minusDays(2),BillingController.Method.UPI,"",""));
  jdbc.update("INSERT INTO enquiries(name,email,business_name,message,created_at,status,notes,follow_up_date) VALUES(?,?,?,?,?,?,?,?)","Analytics lead","analytics@example.test","Analytics Gym","Website",today.atStartOfDay(ZoneId.of("Asia/Kolkata")).toOffsetDateTime(),"CONTACTED","",today);
  clients.createProject(new ClientProjectController.ProjectInput(client,"Analytics deadline","",BigDecimal.ZERO,today.plusDays(7),ClientProjectController.Stage.PLANNED,0));
  var after=analytics.build(3,today);
  assertEquals(3,after.trend().size());
  assertEquals("2025-12",after.trend().getLast().month());
  assertEquals(new BigDecimal("5000.00"),after.invoiced().subtract(before.invoiced()));
  assertEquals(new BigDecimal("2000.00"),after.received().subtract(before.received()));
  assertEquals(before.enquiries()+1,after.enquiries());
  assertEquals(before.overdueInvoices().count()+1,after.overdueInvoices().count());
  assertEquals(before.followUps().count()+1,after.followUps().count());
  assertEquals(before.deadlines().count()+1,after.deadlines().count());
  assertEquals(new BigDecimal("3000.00"),after.overdueInvoices().items().stream().filter(x->x.id()==id).findFirst().orElseThrow().balance());
  billing.record(id,new BillingController.PaymentInput(UUID.randomUUID(),new BigDecimal("3000.00"),today.minusDays(1),BillingController.Method.CASH,"",""));
  assertEquals(before.overdueInvoices().count(),analytics.build(3,today).overdueInvoices().count());
 }
}
