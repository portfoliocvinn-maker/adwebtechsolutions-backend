package in.adwebtechsolutions.agency;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin/billing")
public class BillingController {
 private final JdbcTemplate jdbc;
 private final ObjectMapper mapper;
 public BillingController(JdbcTemplate jdbc,ObjectMapper mapper){this.jdbc=jdbc;this.mapper=mapper;}
 public enum Kind { QUOTE, INVOICE }
 public enum State { DRAFT, ISSUED, ACCEPTED, DECLINED, VOID }
 public enum DiscountMode { FIXED, PERCENT }
 public enum Method { UPI, BANK_TRANSFER, CASH, CARD, OTHER }
 public record Line(@NotBlank @Size(max=200) String description,@NotNull @Min(1) @Max(10000) Integer quantity,
   @NotNull @DecimalMin("0.00") @Digits(integer=9,fraction=2) BigDecimal unitPrice){}
 public record Input(@NotNull @Positive Long clientId,@Positive Long projectId,@NotBlank @Size(max=150) String title,
   @NotNull LocalDate issueDate,LocalDate dueDate,@NotBlank @Size(max=1000) String issuerDetails,
   @NotEmpty @Size(max=30) List<@NotNull @Valid Line> lines,
   @NotNull DiscountMode discountMode,@NotNull @DecimalMin("0") @Digits(integer=12,fraction=2) BigDecimal discountValue,
   @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer=3,fraction=2) BigDecimal taxRate,
   @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer=3,fraction=2) BigDecimal advanceRate,
   @NotNull @Size(max=4000) String notes,Long version){}
 public record Transition(@NotNull State status,@NotNull @PositiveOrZero Long version){}
 public record PaymentInput(@NotNull UUID requestId,@NotNull @DecimalMin("0.01") @Digits(integer=14,fraction=2) BigDecimal amount,
   @NotNull LocalDate paidOn,@NotNull Method method,@NotNull @Size(max=150) String reference,@NotNull @Size(max=1000) String notes){}
 public record Totals(BigDecimal subtotal,BigDecimal discount,BigDecimal tax,BigDecimal total,BigDecimal advance){}
 static BigDecimal money(BigDecimal n){return n.setScale(2,RoundingMode.HALF_UP);}
 static final BigDecimal HUNDRED=new BigDecimal("100");
 static final BigDecimal MAX=new BigDecimal("999999999999.99");
 static ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
 static ResponseStatusException conflict(String message){return new ResponseStatusException(HttpStatus.CONFLICT,message);}
 static Totals calculate(Input x){
  BigDecimal sub=money(x.lines().stream().map(l->l.unitPrice().multiply(BigDecimal.valueOf(l.quantity()))).reduce(BigDecimal.ZERO,BigDecimal::add));
  if(x.discountMode()==DiscountMode.PERCENT&&x.discountValue().compareTo(HUNDRED)>0)throw bad("Discount percentage exceeds 100.");
  BigDecimal discount=money(x.discountMode()==DiscountMode.PERCENT?sub.multiply(x.discountValue()).divide(HUNDRED):x.discountValue());
  if(discount.compareTo(sub)>0)throw bad("Discount exceeds subtotal.");
  BigDecimal net=sub.subtract(discount);
  BigDecimal tax=money(net.multiply(x.taxRate()).divide(HUNDRED));
  BigDecimal total=net.add(tax);
  if(total.signum()<=0||total.compareTo(MAX)>0||sub.compareTo(MAX)>0)throw bad("Total must be positive and within the supported amount.");
  return new Totals(sub,discount,tax,total,money(total.multiply(x.advanceRate()).divide(HUNDRED)));
 }
 private String json(Object value){try{return mapper.writeValueAsString(value);}catch(Exception e){throw new IllegalStateException("Cannot encode billing lines",e);}}
 private Object parsed(String value){try{return mapper.readTree(value);}catch(Exception e){throw new IllegalStateException("Cannot read billing lines",e);}}
 private long insert(String sql,Object... args){
  var key=new GeneratedKeyHolder();
  jdbc.update(c->{var p=c.prepareStatement(sql,new String[]{"id"});for(int i=0;i<args.length;i++)p.setObject(i+1,args[i]);return p;},key);
  return Objects.requireNonNull(key.getKey()).longValue();
 }
 private Map<String,Object> find(long id,boolean lock){
  return jdbc.queryForList("SELECT * FROM billing_documents WHERE id=?"+(lock?" FOR UPDATE":""),id).stream().findFirst()
    .orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Document not found."));
 }
 private long num(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
 private BigDecimal dec(Map<String,Object> row,String key){return (BigDecimal)row.get(key);}
 private BigDecimal paid(long id){return money(jdbc.queryForObject("SELECT COALESCE(SUM(amount),0) FROM billing_payments WHERE invoice_id=?",BigDecimal.class,id));}
 private String number(String kind,long id){return "ADW-"+("QUOTE".equals(kind)?"Q":"I")+"-"+String.format(Locale.ROOT,"%06d",id);}
 private Map<String,Object> render(Map<String,Object> row){
  long id=num(row,"id");String kind=(String)row.get("kind"),status=(String)row.get("status");
  Map<String,Object> m=new LinkedHashMap<>();
  for(String k:List.of("id","kind","status","title","email","subtotal","discount","tax","total","notes","version"))m.put(k,row.get(k));
  for(String[] pair:new String[][]{{"clientId","client_id"},{"projectId","project_id"},{"sourceQuoteId","source_quote_id"},{"businessName","business_name"},{"contactName","contact_name"},{"issuerDetails","issuer_details"},{"issueDate","issue_date"},{"dueDate","due_date"},{"taxRate","tax_rate"},{"advanceRate","advance_rate"}})m.put(pair[0],row.get(pair[1]) instanceof java.sql.Date d?d.toLocalDate():row.get(pair[1]));
  m.put("lines",parsed((String)row.get("lines")));m.put("number",number(kind,id));
  BigDecimal total=dec(row,"total"),received=paid(id);
  m.put("paid",received);m.put("balance",kind.equals("INVOICE")&&status.equals("ISSUED")?total.subtract(received):BigDecimal.ZERO.setScale(2));
  m.put("advance",money(total.multiply(dec(row,"advance_rate")).divide(HUNDRED)));
  m.put("paymentStatus",!kind.equals("INVOICE")||!status.equals("ISSUED")?"NOT_APPLICABLE":received.signum()==0?"UNPAID":received.compareTo(total)==0?"PAID":"PARTIAL");
  return m;
 }
 private Map<String,Object> client(Input x){
  var c=jdbc.queryForList("SELECT business_name,contact_name,email FROM clients WHERE id=?",x.clientId()).stream().findFirst().orElseThrow(()->bad("Choose an existing client."));
  if(x.projectId()!=null&&jdbc.queryForObject("SELECT COUNT(*) FROM agency_projects WHERE id=? AND client_id=?",Long.class,x.projectId(),x.clientId())==0)throw bad("Project must belong to the selected client.");
  if(x.dueDate()!=null&&x.dueDate().isBefore(x.issueDate()))throw bad("Due date precedes document date.");
  return c;
 }
 private Object[] values(Input x,Map<String,Object> c,Totals t){
  return new Object[]{x.clientId(),x.projectId(),c.get("business_name"),c.get("contact_name"),c.get("email"),x.issuerDetails().strip(),x.title().strip(),x.issueDate(),x.dueDate(),json(x.lines()),t.subtotal(),t.discount(),x.taxRate(),t.tax(),t.total(),x.advanceRate(),x.notes().strip()};
 }
 @GetMapping("/documents")
 public Map<String,Object> list(@RequestParam Kind kind,@RequestParam(defaultValue="0") int page){
  if(page<0||page>10000)throw bad("Invalid page.");
  long total=jdbc.queryForObject("SELECT COUNT(*) FROM billing_documents WHERE kind=?",Long.class,kind.name());
  var rows=jdbc.queryForList("SELECT * FROM billing_documents WHERE kind=? ORDER BY id DESC LIMIT 20 OFFSET ?",kind.name(),page*20).stream().map(this::render).toList();
  return Map.of("items",rows,"total",total,"pages",(total+19)/20);
 }
 // Internal customer projection: enforce ownership before rendering any document.
 Map<String,Object> customerDocuments(long clientId,Kind kind,int page){
  if(page<0||page>10000)throw bad("Invalid page.");
  String where=" WHERE client_id=? AND kind=? AND status IN ('ISSUED','ACCEPTED','DECLINED')";
  long total=jdbc.queryForObject("SELECT COUNT(*) FROM billing_documents"+where,Long.class,clientId,kind.name());
  var rows=jdbc.queryForList("SELECT * FROM billing_documents"+where+" ORDER BY id DESC LIMIT 20 OFFSET ?",clientId,kind.name(),page*20).stream().map(this::renderCustomer).toList();
  return Map.of("items",rows,"total",total,"pages",(total+19)/20);
 }
 private Map<String,Object> renderCustomer(Map<String,Object> row){
  var m=render(row);
  for(String k:List.of("clientId","projectId","sourceQuoteId","version"))m.remove(k);
  return m;
 }
 @GetMapping("/documents/{id}")
 public Map<String,Object> detail(@PathVariable long id){return render(find(id,false));}
 @PostMapping("/documents") @ResponseStatus(HttpStatus.CREATED) @Transactional
 public Map<String,Object> create(@RequestParam Kind kind,@Valid @RequestBody Input x){
  Totals t=calculate(x);Object[] v=values(x,client(x),t);
  var args=new ArrayList<Object>();args.add(kind.name());args.addAll(Arrays.asList(v));
  long id=insert("INSERT INTO billing_documents(kind,client_id,project_id,business_name,contact_name,email,issuer_details,title,issue_date,due_date,lines,subtotal,discount,tax_rate,tax,total,advance_rate,notes) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",args.toArray());
  return render(find(id,false));
 }
 @PostMapping("/documents/{id}") @Transactional
 public Map<String,Object> edit(@PathVariable long id,@Valid @RequestBody Input x){
  var old=find(id,true);
  if(!"DRAFT".equals(old.get("status"))||!Objects.equals(x.version(),num(old,"version")))throw conflict("Only the current draft can be edited.");
  if(old.get("source_quote_id")!=null)throw conflict("Converted quotation is fixed; void and create a separate invoice if corrections are required.");
  var args=new ArrayList<Object>(Arrays.asList(values(x,client(x),calculate(x))));args.add(id);
  jdbc.update("UPDATE billing_documents SET client_id=?,project_id=?,business_name=?,contact_name=?,email=?,issuer_details=?,title=?,issue_date=?,due_date=?,lines=?,subtotal=?,discount=?,tax_rate=?,tax=?,total=?,advance_rate=?,notes=?,version=version+1 WHERE id=?",args.toArray());
  return render(find(id,false));
 }
 @PostMapping("/documents/{id}/status") @Transactional
 public Map<String,Object> transition(@PathVariable long id,@Valid @RequestBody Transition x){
  var row=find(id,true);State from=State.valueOf((String)row.get("status")),to=x.status();boolean quote="QUOTE".equals(row.get("kind"));
  if(x.version()!=num(row,"version"))throw conflict("Document changed. Reload.");
  boolean allowed=(from==State.DRAFT&&(to==State.ISSUED||to==State.VOID))||(from==State.ISSUED&&(to==State.VOID||(quote&&(to==State.ACCEPTED||to==State.DECLINED))));
  if(!allowed||(!quote&&to==State.VOID&&paid(id).signum()>0))throw conflict("This status change is not allowed.");
  jdbc.update("UPDATE billing_documents SET status=?,version=version+1 WHERE id=?",to.name(),id);
  return render(find(id,false));
 }
 @PostMapping("/documents/{id}/convert") @Transactional @ResponseStatus(HttpStatus.CREATED)
 public Map<String,Object> convert(@PathVariable long id){
  var quote=find(id,true);
  if(!"QUOTE".equals(quote.get("kind"))||!"ACCEPTED".equals(quote.get("status")))throw conflict("Only accepted quotations can be converted.");
  if(jdbc.queryForObject("SELECT COUNT(*) FROM billing_documents WHERE source_quote_id=?",Long.class,id)>0)throw conflict("This quotation already has an invoice.");
  long invoice=insert("INSERT INTO billing_documents(kind,client_id,project_id,source_quote_id,business_name,contact_name,email,issuer_details,title,issue_date,lines,subtotal,discount,tax_rate,tax,total,advance_rate,notes) SELECT 'INVOICE',client_id,project_id,id,business_name,contact_name,email,issuer_details,title,?,lines,subtotal,discount,tax_rate,tax,total,advance_rate,notes FROM billing_documents WHERE id=?",LocalDate.now(ZoneId.of("Asia/Kolkata")),id);
  return render(find(invoice,false));
 }
 private Map<String,Object> payment(Map<String,Object> r){
  Map<String,Object> m=new LinkedHashMap<>();
  for(String k:List.of("id","amount","method","reference","notes"))m.put(k,r.get(k));
  m.put("invoiceId",r.get("invoice_id"));m.put("paidOn",r.get("paid_on") instanceof java.sql.Date d?d.toLocalDate():r.get("paid_on"));m.put("requestId",r.get("request_id"));m.put("invoiceNumber",number("INVOICE",num(r,"invoice_id")));return m;
 }
 @GetMapping("/payments")
 public Map<String,Object> payments(@RequestParam(defaultValue="0") int page,@RequestParam(required=false) Long invoiceId){
  if(page<0||page>10000)throw bad("Invalid page.");
  String where=invoiceId==null?"":" WHERE invoice_id=?";
  Object[] filter=invoiceId==null?new Object[]{}:new Object[]{invoiceId};
  long total=jdbc.queryForObject("SELECT COUNT(*) FROM billing_payments"+where,Long.class,filter);
  var args=new ArrayList<Object>(Arrays.asList(filter));args.add(page*20);
  return Map.of("items",jdbc.queryForList("SELECT * FROM billing_payments"+where+" ORDER BY id DESC LIMIT 20 OFFSET ?",args.toArray()).stream().map(this::payment).toList(),"total",total,"pages",(total+19)/20);
 }
 @PostMapping("/documents/{id}/payments") @Transactional @ResponseStatus(HttpStatus.CREATED)
 public Map<String,Object> record(@PathVariable long id,@Valid @RequestBody PaymentInput x){
  var row=find(id,true);
  if(!"INVOICE".equals(row.get("kind"))||!"ISSUED".equals(row.get("status")))throw conflict("Payments require an issued invoice.");
  var existing=jdbc.queryForList("SELECT * FROM billing_payments WHERE request_id=?",x.requestId().toString());
  if(!existing.isEmpty()){
   var p=existing.getFirst();
   if(num(p,"invoice_id")!=id||dec(p,"amount").compareTo(x.amount())!=0||!p.get("paid_on").toString().equals(x.paidOn().toString())||!p.get("method").equals(x.method().name())||!p.get("reference").equals(x.reference().strip())||!p.get("notes").equals(x.notes().strip()))throw conflict("Payment request already used.");
   return payment(p);
  }
  if(x.paidOn().isAfter(LocalDate.now(ZoneId.of("Asia/Kolkata"))))throw bad("Payment date cannot be in the future.");
  if(x.amount().compareTo(dec(row,"total").subtract(paid(id)))>0)throw bad("Payment exceeds outstanding balance.");
  long paymentId=insert("INSERT INTO billing_payments(invoice_id,request_id,amount,paid_on,method,reference,notes) VALUES(?,?,?,?,?,?,?)",id,x.requestId().toString(),x.amount(),x.paidOn(),x.method().name(),x.reference().strip(),x.notes().strip());
  return payment(jdbc.queryForMap("SELECT * FROM billing_payments WHERE id=?",paymentId));
 }
 @GetMapping("/summary")
 public Map<String,BigDecimal> summary(){
  var totals=jdbc.queryForMap("SELECT (SELECT COALESCE(SUM(total),0) FROM billing_documents WHERE kind='QUOTE' AND status IN ('ISSUED','ACCEPTED')) AS quoted, (SELECT COALESCE(SUM(total),0) FROM billing_documents WHERE kind='INVOICE' AND status='ISSUED') AS invoiced, (SELECT COALESCE(SUM(amount),0) FROM billing_payments) AS received");
  BigDecimal quoted=dec(totals,"quoted"),invoiced=dec(totals,"invoiced"),received=dec(totals,"received");
  return Map.of("quoted",money(quoted),"invoiced",money(invoiced),"received",money(received),"outstanding",money(invoiced.subtract(received)));
 }
}
