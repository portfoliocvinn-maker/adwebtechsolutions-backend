package in.adwebtechsolutions.agency;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest @AutoConfigureMockMvc @Transactional
class BillingTest {
 @Autowired BillingController billing;
 @Autowired ClientProjectController clients;
 @Autowired MockMvc mvc;
 @Autowired ObjectMapper mapper;
 @Autowired JdbcTemplate jdbc;
 @Test void endpointsRequireAdmin()throws Exception{
  mvc.perform(get("/api/admin/billing/summary")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/admin/billing/documents").param("kind","QUOTE")).andExpect(status().isUnauthorized());
  mvc.perform(get("/api/admin/billing/payments")).andExpect(status().isUnauthorized());
  mvc.perform(post("/api/admin/billing/documents").param("kind","INVOICE").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
  mvc.perform(post("/api/admin/billing/documents/1/payments").contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
 }
 @Test void calculatesConvertsAndRecordsPaymentsExactly(){
  long client=clients.createClient(new ClientProjectController.ClientInput("Billing test","Owner","owner@example.test","","")).get("id");
  var input=new BillingController.Input(client,null,"Website",LocalDate.of(2026,1,1),null,"ADWebTechSolutions, Guntur",
    List.of(new BillingController.Line("Website",2,new BigDecimal("2500.25"))),BillingController.DiscountMode.PERCENT,
    new BigDecimal("10"),new BigDecimal("18"),new BigDecimal("50"),"",null);
  var totals=BillingController.calculate(input);
  assertEquals(new BigDecimal("5000.50"),totals.subtotal());
  assertEquals(new BigDecimal("500.05"),totals.discount());
  assertEquals(new BigDecimal("810.08"),totals.tax());
  assertEquals(new BigDecimal("5310.53"),totals.total());
  var quote=billing.create(BillingController.Kind.QUOTE,input);long q=((Number)quote.get("id")).longValue();
  assertEquals("DRAFT",quote.get("status"));
  billing.transition(q,new BillingController.Transition(BillingController.State.ISSUED,0L));
  assertThrows(ResponseStatusException.class,()->billing.edit(q,input));
  billing.transition(q,new BillingController.Transition(BillingController.State.ACCEPTED,1L));
  var invoice=billing.convert(q);long i=((Number)invoice.get("id")).longValue();
  assertEquals(totals.total(),invoice.get("total"));
  assertThrows(ResponseStatusException.class,()->billing.convert(q));
  var first=new BillingController.PaymentInput(UUID.randomUUID(),new BigDecimal("1000.00"),LocalDate.of(2026,1,1),BillingController.Method.UPI,"Ref",""); 
  assertThrows(ResponseStatusException.class,()->billing.record(i,first));
  billing.transition(i,new BillingController.Transition(BillingController.State.ISSUED,0L));
  var paid=billing.record(i,first);assertEquals(paid.get("id"),billing.record(i,first).get("id"));
  assertEquals(new BigDecimal("4310.53"),billing.detail(i).get("balance"));
  assertEquals("PARTIAL",billing.detail(i).get("paymentStatus"));
  assertThrows(ResponseStatusException.class,()->billing.record(i,new BillingController.PaymentInput(UUID.randomUUID(),new BigDecimal("5000"),LocalDate.of(2026,1,1),BillingController.Method.CASH,"","")));
  assertThrows(ResponseStatusException.class,()->billing.transition(i,new BillingController.Transition(BillingController.State.VOID,1L)));
  billing.record(i,new BillingController.PaymentInput(UUID.randomUUID(),new BigDecimal("4310.53"),LocalDate.of(2026,1,1),BillingController.Method.BANK_TRANSFER,"",""));
  assertEquals("PAID",billing.detail(i).get("paymentStatus"));
  assertEquals(new BigDecimal("0.00"),billing.detail(i).get("balance"));
  assertEquals(2L,billing.payments(0,i).get("total"));
 }
}
