package in.adwebtechsolutions.agency;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/admin")
public class ClientProjectController {
 private final JdbcTemplate jdbc;
 public ClientProjectController(JdbcTemplate jdbc){this.jdbc=jdbc;}
 public enum Stage { PLANNED, IN_PROGRESS, REVIEW, COMPLETED, ON_HOLD, CANCELLED }
 public record ClientInput(@NotBlank @Size(max=150) String businessName,
   @NotBlank @Size(max=100) String contactName,@NotNull @Email @Size(max=254) String email,
   @NotNull @Size(max=40) String phone,@NotNull @Size(max=4000) String notes){}
 public record ProjectInput(@NotNull @Positive Long clientId,@NotBlank @Size(max=150) String title,
   @NotNull @Size(max=4000) String requirements,@NotNull @DecimalMin("0.00") @Digits(integer=12,fraction=2) BigDecimal budget,
   LocalDate dueDate,@NotNull Stage stage,@NotNull @Min(0) @Max(100) Integer progress){}
 public record Client(long id,String businessName,String contactName,String email,String phone,String notes){}
 public record Project(long id,long clientId,String businessName,String title,String requirements,BigDecimal budget,LocalDate dueDate,Stage stage,int progress){}
 public record Page<T>(List<T> items,long total,int pages){}
 private static final int SIZE=25;
 private int offset(int page){if(page<0||page>10000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid page.");return page*SIZE;}
 private String search(String q){if(q.length()>150)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Search too long.");return q.strip().toLowerCase(java.util.Locale.ROOT);}
 private long count(String sql,Object... args){Long n=jdbc.queryForObject(sql,Long.class,args);return n==null?0:n;}
 private <T> Page<T> page(List<T> rows,long count){return new Page<>(rows,count,(int)((count+SIZE-1)/SIZE));}
 private Client client(ResultSet r,int n)throws SQLException{return new Client(r.getLong("id"),r.getString("business_name"),r.getString("contact_name"),r.getString("email"),r.getString("phone"),r.getString("notes"));}
 private Project project(ResultSet r,int n)throws SQLException{return new Project(r.getLong("id"),r.getLong("client_id"),r.getString("business_name"),r.getString("title"),r.getString("requirements"),r.getBigDecimal("budget"),r.getObject("due_date",LocalDate.class),Stage.valueOf(r.getString("stage")),r.getInt("progress"));}
 private long insert(String sql,Object... args){
  var keys=new GeneratedKeyHolder();
  jdbc.update(c->{PreparedStatement p=c.prepareStatement(sql,new String[]{"id"});for(int i=0;i<args.length;i++)p.setObject(i+1,args[i]);return p;},keys);
  return java.util.Objects.requireNonNull(keys.getKey()).longValue();
 }
 private void exists(int changed){if(changed==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Record not found.");}
 private void requireClient(long id){if(count("SELECT COUNT(*) FROM clients WHERE id=?",id)==0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose an existing client.");}
 private int progress(ProjectInput x){return x.stage()==Stage.COMPLETED?100:x.progress();}
 @GetMapping("/clients")
 public Page<Client> clients(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="") String q){
  int offset=offset(page);String s=search(q);
  String where=" WHERE (POSITION(? IN LOWER(business_name))>0 OR POSITION(? IN LOWER(contact_name))>0 OR POSITION(? IN LOWER(email))>0)";
  return page(jdbc.query("SELECT * FROM clients"+where+" ORDER BY id DESC LIMIT ? OFFSET ?",this::client,s,s,s,SIZE,offset),count("SELECT COUNT(*) FROM clients"+where,s,s,s));
 }
 @PostMapping("/clients") @ResponseStatus(HttpStatus.CREATED)
 public Map<String,Long> createClient(@Valid @RequestBody ClientInput x){
  return Map.of("id",insert("INSERT INTO clients(business_name,contact_name,email,phone,notes) VALUES(?,?,?,?,?)",x.businessName().strip(),x.contactName().strip(),x.email().strip(),x.phone().strip(),x.notes().strip()));
 }
 @PostMapping("/clients/{id}")
 public Map<String,Long> updateClient(@PathVariable long id,@Valid @RequestBody ClientInput x){
  exists(jdbc.update("UPDATE clients SET business_name=?,contact_name=?,email=?,phone=?,notes=? WHERE id=?",x.businessName().strip(),x.contactName().strip(),x.email().strip(),x.phone().strip(),x.notes().strip(),id));return Map.of("id",id);
 }
 @GetMapping("/projects")
 public Page<Project> projects(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="") String q,@RequestParam(required=false) Stage stage){
  int offset=offset(page);String s=search(q);
  String from=" FROM agency_projects p JOIN clients c ON c.id=p.client_id WHERE (POSITION(? IN LOWER(p.title))>0 OR POSITION(? IN LOWER(c.business_name))>0)";
  var args=new java.util.ArrayList<Object>(List.of(s,s));
  if(stage!=null){from+=" AND p.stage=?";args.add(stage.name());}
  long total=count("SELECT COUNT(*)"+from,args.toArray());args.add(SIZE);args.add(offset);
  return page(jdbc.query("SELECT p.*,c.business_name"+from+" ORDER BY p.id DESC LIMIT ? OFFSET ?",this::project,args.toArray()),total);
 }
 @PostMapping("/projects") @ResponseStatus(HttpStatus.CREATED) @Transactional
 public Map<String,Long> createProject(@Valid @RequestBody ProjectInput x){
  requireClient(x.clientId());return Map.of("id",insert("INSERT INTO agency_projects(client_id,title,requirements,budget,due_date,stage,progress) VALUES(?,?,?,?,?,?,?)",x.clientId(),x.title().strip(),x.requirements().strip(),x.budget(),x.dueDate(),x.stage().name(),progress(x)));
 }
 @PostMapping("/projects/{id}") @Transactional
 public Map<String,Long> updateProject(@PathVariable long id,@Valid @RequestBody ProjectInput x){
  requireClient(x.clientId());exists(jdbc.update("UPDATE agency_projects SET client_id=?,title=?,requirements=?,budget=?,due_date=?,stage=?,progress=? WHERE id=?",x.clientId(),x.title().strip(),x.requirements().strip(),x.budget(),x.dueDate(),x.stage().name(),progress(x),id));return Map.of("id",id);
 }
 @GetMapping("/project-summary")
 public Map<String,Long> summary(){return Map.of("clients",count("SELECT COUNT(*) FROM clients"),"projects",count("SELECT COUNT(*) FROM agency_projects"),"active",count("SELECT COUNT(*) FROM agency_projects WHERE stage IN ('PLANNED','IN_PROGRESS','REVIEW')"),"completed",count("SELECT COUNT(*) FROM agency_projects WHERE stage='COMPLETED'"));}
}
