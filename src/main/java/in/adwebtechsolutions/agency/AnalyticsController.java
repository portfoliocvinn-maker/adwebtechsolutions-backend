package in.adwebtechsolutions.agency;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/admin/analytics")
public class AnalyticsController {
 private final JdbcTemplate jdbc;
 private static final ZoneId INDIA=ZoneId.of("Asia/Kolkata");
 public AnalyticsController(JdbcTemplate jdbc){this.jdbc=jdbc;}
 public record Month(String month,BigDecimal invoiced,BigDecimal received,long enquiries){}
 public record Alert(long id,String label,String business,String date,String status,BigDecimal balance){}
 public record Alerts(long count,List<Alert> items){}
 public record Report(String asOf,String from,int months,List<Month> trend,BigDecimal invoiced,BigDecimal received,
 long enquiries,long won,long lost,long totalLeads,BigDecimal winRate,Alerts followUps,Alerts deadlines,Alerts overdueInvoices){}
 private BigDecimal amount(String sql,Object... args){
  return jdbc.queryForObject(sql,BigDecimal.class,args).setScale(2,RoundingMode.HALF_UP);
 }
 private long count(String sql,Object... args){return jdbc.queryForObject(sql,Long.class,args);}
 private Alerts alerts(String select,String from,Object... args){
  long n=count("SELECT COUNT(*) "+from,args);
  var rows=jdbc.query(select+" "+from+" ORDER BY due ASC,id ASC LIMIT 25",(r,i)->new Alert(r.getLong("id"),r.getString("label"),r.getString("business"),r.getString("due"),r.getString("status"),r.getBigDecimal("balance")),args);
  return new Alerts(n,rows);
 }
 @GetMapping
 @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
 public Report report(@RequestParam(defaultValue="6") int months){
  if(months!=3&&months!=6&&months!=12)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose 3, 6 or 12 months.");
  return build(months,LocalDate.now(INDIA));
 }
 Report build(int months,LocalDate today){
  var first=YearMonth.from(today).minusMonths(months-1);
  var series=new ArrayList<Month>();
  BigDecimal invoiced=BigDecimal.ZERO.setScale(2),received=BigDecimal.ZERO.setScale(2);
  long enquiries=0;
  for(int i=0;i<months;i++){
   var ym=first.plusMonths(i);LocalDate start=ym.atDay(1),end=ym.plusMonths(1).atDay(1);
   if(end.isAfter(today.plusDays(1)))end=today.plusDays(1);
   BigDecimal billed=amount("SELECT COALESCE(SUM(total),0) FROM billing_documents WHERE kind='INVOICE' AND status='ISSUED' AND issue_date>=? AND issue_date<?",start,end);
   BigDecimal cash=amount("SELECT COALESCE(SUM(amount),0) FROM billing_payments WHERE paid_on>=? AND paid_on<?",start,end);
   long leads=count("SELECT COUNT(*) FROM enquiries WHERE created_at>=? AND created_at<?",start.atStartOfDay(INDIA).toOffsetDateTime(),end.atStartOfDay(INDIA).toOffsetDateTime());
   series.add(new Month(ym.toString(),billed,cash,leads));invoiced=invoiced.add(billed);received=received.add(cash);enquiries+=leads;
  }
  long won=count("SELECT COUNT(*) FROM enquiries WHERE status='WON'");
  long lost=count("SELECT COUNT(*) FROM enquiries WHERE status='LOST'");
  long total=count("SELECT COUNT(*) FROM enquiries");
  BigDecimal rate=won+lost==0?null:BigDecimal.valueOf(won).multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(won+lost),1,RoundingMode.HALF_UP);
  LocalDate horizon=today.plusDays(14);
  String follow="FROM enquiries WHERE follow_up_date IS NOT NULL AND follow_up_date<=? AND status IN ('NEW','CONTACTED','QUOTED')";
  Alerts followUps=alerts("SELECT id,name AS label,business_name AS business,follow_up_date AS due,status,CAST(NULL AS DECIMAL(16,2)) AS balance",follow,horizon);
  String project="FROM agency_projects p JOIN clients c ON c.id=p.client_id WHERE p.due_date IS NOT NULL AND p.due_date<=? AND p.stage NOT IN ('COMPLETED','CANCELLED')";
  long projectCount=count("SELECT COUNT(*) "+project,horizon);
  var projects=jdbc.query("SELECT p.id,p.title,c.business_name,p.due_date,p.stage "+project+" ORDER BY p.due_date,p.id LIMIT 25",(r,i)->new Alert(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),null),horizon);
  String outstanding="FROM (SELECT d.id,d.title,d.business_name,d.due_date,d.status,d.total-COALESCE(SUM(p.amount),0) AS balance FROM billing_documents d LEFT JOIN billing_payments p ON p.invoice_id=d.id WHERE d.kind='INVOICE' AND d.status='ISSUED' AND d.due_date<? GROUP BY d.id,d.title,d.business_name,d.due_date,d.status,d.total) x WHERE x.balance>0";
  Alerts overdue=alerts("SELECT id,title AS label,business_name AS business,due_date AS due,status,balance",outstanding,today);
  return new Report(today.toString(),first.atDay(1).toString(),months,series,invoiced,received,enquiries,won,lost,total,rate,followUps,new Alerts(projectCount,projects),overdue);
 }
}
