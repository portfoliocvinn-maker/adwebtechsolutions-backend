package in.adwebtechsolutions.agency;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class CustomerPortalController {
 private final JdbcTemplate jdbc;
 private final JwtEncoder encoder;
 private final BillingController billing;
 private final BCryptPasswordEncoder bcrypt=new BCryptPasswordEncoder(12);
 private final SecureRandom random=new SecureRandom();
 private final String dummy=bcrypt.encode("invalid-customer-credential-placeholder");
 private long windowStart=System.nanoTime();private int attempts=0;
 public CustomerPortalController(JdbcTemplate jdbc,JwtEncoder encoder,BillingController billing){this.jdbc=jdbc;this.encoder=encoder;this.billing=billing;}
 public record Invite(@NotBlank @Email @Size(max=254) String email){}
 public record Activate(@NotBlank @Size(max=100) String code,@NotBlank @Size(min=12,max=72) String password){}
 public record Login(@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(max=72) String password){}
 public record Update(@NotBlank @Size(max=2000) String message,@NotNull @Size(max=1000) String previewUrl){}
 private ResponseStatusException invalid(){return new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid credentials or expired access.");}
 private ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
 private synchronized void rateLimit(){
  long now=System.nanoTime();if(now-windowStart>=60_000_000_000L){windowStart=now;attempts=0;}
  if(attempts>=30)throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Try again shortly.");attempts++;
 }
 private String email(String value){return value.strip().toLowerCase(Locale.ROOT);}
 private boolean validPassword(String s){return s.length()>=12&&s.getBytes(StandardCharsets.UTF_8).length<=72;}
 private String hash(String code){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
 private long id(Map<String,Object> row,String key){return ((Number)row.get(key)).longValue();}
 private OffsetDateTime now(){return OffsetDateTime.now(ZoneOffset.UTC);}
 private <T> ResponseEntity<T> privateResponse(T body){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);}
 @GetMapping("/api/admin/portal/accounts/{clientId}")
 public ResponseEntity<Map<String,Object>> account(@PathVariable long clientId){
  var rows=jdbc.queryForList("SELECT email,enabled,password_hash,invite_expires FROM customer_accounts WHERE client_id=?",clientId);
  if(rows.isEmpty())return privateResponse(Map.of("status","NOT_CREATED"));
  var r=rows.getFirst();String status=!Boolean.TRUE.equals(r.get("enabled"))?"DISABLED":r.get("password_hash")!=null?"ACTIVE":"INVITED";
  return privateResponse(Map.of("email",r.get("email"),"status",status));
 }
 @PostMapping("/api/admin/portal/accounts/{clientId}/invite") @Transactional
 public ResponseEntity<Map<String,Object>> invite(@PathVariable long clientId,@Valid @RequestBody Invite input){
  var client=jdbc.queryForList("SELECT id FROM clients WHERE id=? FOR UPDATE",clientId);
  if(client.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Client not found.");
  String mail=email(input.email());byte[] bytes=new byte[32];random.nextBytes(bytes);
  String code=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  OffsetDateTime expiry=now().plusHours(48);
  try{
   int changed=jdbc.update("UPDATE customer_accounts SET email=?,password_hash=NULL,invite_hash=?,invite_expires=?,enabled=TRUE,session_version=session_version+1 WHERE client_id=?",mail,hash(code),expiry,clientId);
   if(changed==0)jdbc.update("INSERT INTO customer_accounts(client_id,email,invite_hash,invite_expires) VALUES(?,?,?,?)",clientId,mail,hash(code),expiry);
  }catch(DuplicateKeyException e){throw new ResponseStatusException(HttpStatus.CONFLICT,"Email already assigned to another customer account.");}
  return privateResponse(Map.of("code",code,"email",mail,"expiresAt",expiry));
 }
 @PostMapping("/api/admin/portal/accounts/{clientId}/disable") @Transactional
 public ResponseEntity<Map<String,Object>> disable(@PathVariable long clientId){
  jdbc.update("UPDATE customer_accounts SET enabled=FALSE,password_hash=NULL,invite_hash=NULL,invite_expires=NULL,session_version=session_version+1 WHERE client_id=?",clientId);
  return privateResponse(Map.of("status","DISABLED"));
 }
 @PostMapping("/api/customer/activate") @Transactional
 public ResponseEntity<Map<String,Object>> activate(@Valid @RequestBody Activate input){
  rateLimit();if(!validPassword(input.password()))throw bad("Password must be at least 12 characters and at most 72 UTF-8 bytes.");
  String digest=hash(input.code().strip());
  int changed=jdbc.update("UPDATE customer_accounts SET password_hash=?,invite_hash=NULL,invite_expires=NULL,session_version=session_version+1 WHERE invite_hash=? AND invite_expires>? AND enabled=TRUE",bcrypt.encode(input.password()),digest,now());
  if(changed!=1)throw invalid();
  return privateResponse(Map.of("status","ACTIVE"));
 }
 @PostMapping("/api/customer/login")
 public ResponseEntity<Map<String,Object>> login(@Valid @RequestBody Login input){
  rateLimit();
  var rows=jdbc.queryForList("SELECT client_id,password_hash,enabled,session_version FROM customer_accounts WHERE email=?",email(input.email()));
  Map<String,Object> row=rows.isEmpty()?Map.of():rows.getFirst();
  String stored=row.get("password_hash") instanceof String s?s:dummy;
  boolean match=input.password().getBytes(StandardCharsets.UTF_8).length<=72&&bcrypt.matches(input.password(),stored);
  if(!match||row.get("password_hash")==null||!Boolean.TRUE.equals(row.get("enabled")))throw invalid();
  Instant t=Instant.now();
  var claims=JwtClaimsSet.builder().issuer(SecurityConfig.ISSUER).subject("customer:"+id(row,"client_id")).issuedAt(t).expiresAt(t.plusSeconds(1800)).claim("scope","customer").claim("sv",id(row,"session_version")).build();
  String token=encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
  return privateResponse(Map.of("token",token,"expiresIn",1800));
 }
 long customer(Jwt jwt){
  if(jwt==null||!jwt.getSubject().startsWith("customer:")||!"customer".equals(jwt.getClaimAsString("scope")))throw invalid();
  long clientId;
  try{clientId=Long.parseLong(jwt.getSubject().substring(9));}catch(Exception e){throw invalid();}
  Object version=jwt.getClaims().get("sv");
  if(!(version instanceof Number n))throw invalid();
  Long count=jdbc.queryForObject("SELECT COUNT(*) FROM customer_accounts WHERE client_id=? AND enabled=TRUE AND password_hash IS NOT NULL AND session_version=?",Long.class,clientId,n.longValue());
  if(count==null||count!=1)throw invalid();
  return clientId;
 }
 @PostMapping("/api/customer/logout")
 public ResponseEntity<Map<String,Object>> logout(@AuthenticationPrincipal Jwt jwt){
  long client=customer(jwt);
  jdbc.update("UPDATE customer_accounts SET session_version=session_version+1 WHERE client_id=? AND session_version=?",client,((Number)jwt.getClaims().get("sv")).longValue());
  return privateResponse(Map.of("status","SIGNED_OUT"));
 }
 @GetMapping("/api/customer/profile")
 public ResponseEntity<Map<String,Object>> profile(@AuthenticationPrincipal Jwt jwt){
  long client=customer(jwt);
  var row=jdbc.queryForMap("SELECT c.business_name,c.contact_name,a.email FROM clients c JOIN customer_accounts a ON a.client_id=c.id WHERE c.id=?",client);
  return privateResponse(Map.of("businessName",row.get("business_name"),"contactName",row.get("contact_name"),"email",row.get("email")));
 }
 private int offset(int page){if(page<0||page>10000)throw bad("Invalid page.");return page*20;}
 private Map<String,Object> page(List<?> rows,long count){return Map.of("items",rows,"total",count,"pages",(count+19)/20);}
 public record Project(long id,String title,String stage,int progress,LocalDate dueDate){}
 public record PublishedUpdate(long id,String message,String previewUrl,OffsetDateTime createdAt){}
 @GetMapping("/api/customer/projects")
 public ResponseEntity<Map<String,Object>> projects(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") int page){
  long client=customer(jwt);int offset=offset(page);
  var rows=jdbc.query("SELECT id,title,stage,progress,due_date FROM agency_projects WHERE client_id=? ORDER BY id DESC LIMIT 20 OFFSET ?",(r,n)->new Project(r.getLong(1),r.getString(2),r.getString(3),r.getInt(4),r.getObject(5,LocalDate.class)),client,offset);
  return privateResponse(page(rows,jdbc.queryForObject("SELECT COUNT(*) FROM agency_projects WHERE client_id=?",Long.class,client)));
 }
 @GetMapping("/api/customer/documents")
 public ResponseEntity<Map<String,Object>> documents(@AuthenticationPrincipal Jwt jwt,@RequestParam BillingController.Kind kind,@RequestParam(defaultValue="0") int page){
  return privateResponse(billing.customerDocuments(customer(jwt),kind,page));
 }
 @GetMapping("/api/customer/payments")
 public ResponseEntity<Map<String,Object>> payments(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="0") int page){
  long client=customer(jwt);int offset=offset(page);
  String from=" FROM billing_payments p JOIN billing_documents d ON d.id=p.invoice_id WHERE d.client_id=? AND d.kind='INVOICE' AND d.status='ISSUED'";
  var rows=jdbc.query("SELECT p.id,p.invoice_id,p.amount,p.paid_on,p.method"+from+" ORDER BY p.id DESC LIMIT 20 OFFSET ?",(r,n)->Map.of("id",r.getLong(1),"invoiceNumber","ADW-I-"+String.format(Locale.ROOT,"%06d",r.getLong(2)),"amount",r.getBigDecimal(3),"paidOn",r.getObject(4,LocalDate.class),"method",r.getString(5)),client,offset);
  return privateResponse(page(rows,jdbc.queryForObject("SELECT COUNT(*)"+from,Long.class,client)));
 }
 private long projectOwner(long projectId,boolean lock){
  return jdbc.queryForList("SELECT client_id FROM agency_projects WHERE id=?"+(lock?" FOR UPDATE":""),projectId).stream().findFirst().map(r->id(r,"client_id")).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Project not found."));
 }
 private Map<String,Object> updates(long projectId,long client,int page){
  int offset=offset(page);
  String from=" FROM customer_project_updates WHERE project_id=? AND client_id=?";
  var rows=jdbc.query("SELECT id,message,preview_url,created_at"+from+" ORDER BY id DESC LIMIT 20 OFFSET ?",(r,n)->new PublishedUpdate(r.getLong(1),r.getString(2),r.getString(3),r.getObject(4,OffsetDateTime.class)),projectId,client,offset);
  return page(rows,jdbc.queryForObject("SELECT COUNT(*)"+from,Long.class,projectId,client));
 }
 @GetMapping("/api/customer/projects/{id}/updates")
 public ResponseEntity<Map<String,Object>> customerUpdates(@AuthenticationPrincipal Jwt jwt,@PathVariable long id,@RequestParam(defaultValue="0") int page){
  long client=customer(jwt);
  if(projectOwner(id,false)!=client)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Project not found.");
  return privateResponse(updates(id,client,page));
 }
 @GetMapping("/api/admin/portal/projects/{id}/updates")
 public ResponseEntity<Map<String,Object>> adminUpdates(@PathVariable long id,@RequestParam(defaultValue="0") int page){
  return privateResponse(updates(id,projectOwner(id,false),page));
 }
 private String preview(String value){
  String url=value.strip();if(url.isEmpty())return url;
  try{URI u=URI.create(url);if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null)throw new IllegalArgumentException();return url;}catch(IllegalArgumentException e){throw bad("Use a valid HTTPS preview link.");}
 }
 @PostMapping("/api/admin/portal/projects/{id}/updates") @Transactional
 public ResponseEntity<Map<String,Object>> publishUpdate(@PathVariable long id,@Valid @RequestBody Update input){
  long client=projectOwner(id,true);
  jdbc.update("INSERT INTO customer_project_updates(project_id,client_id,message,preview_url) VALUES(?,?,?,?)",id,client,input.message().strip(),preview(input.previewUrl()));
  return privateResponse(updates(id,client,0));
 }
 @PostMapping("/api/admin/portal/projects/{id}/updates/{updateId}/remove") @Transactional
 public ResponseEntity<Map<String,Object>> removeUpdate(@PathVariable long id,@PathVariable long updateId){
  long client=projectOwner(id,true);
  jdbc.update("DELETE FROM customer_project_updates WHERE id=? AND project_id=? AND client_id=?",updateId,id,client);
  return privateResponse(updates(id,client,0));
 }
}
