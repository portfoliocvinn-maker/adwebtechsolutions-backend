package in.adwebtechsolutions.agency;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.util.*;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class SiteContentController {
 private final JdbcTemplate jdbc;
 private final ObjectMapper mapper;
 public SiteContentController(JdbcTemplate jdbc,ObjectMapper mapper){this.jdbc=jdbc;this.mapper=mapper;}
 public record Snapshot(long version,JsonNode content){}
 public record Publish(Long version,JsonNode content){}
 private static final int MAX_PAYLOAD=2_000_000;
 private ResponseStatusException bad(String msg){return new ResponseStatusException(HttpStatus.BAD_REQUEST,msg);}
 private Snapshot read(){
  return jdbc.query("SELECT version,payload FROM site_content WHERE id=1",(r,n)->{
   try{return new Snapshot(r.getLong("version"),mapper.readTree(r.getString("payload")));}
   catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException("Invalid stored content",e);}
  }).stream().findFirst().orElse(new Snapshot(0,null));
 }
 @GetMapping({"/api/content","/api/admin/content"})
 public ResponseEntity<Snapshot> content(){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(read());}
 @PostMapping("/api/admin/content")
 public ResponseEntity<Snapshot> publish(@RequestBody Publish input){
  if(input==null||input.version()==null||input.version()<0||input.version()==Long.MAX_VALUE||input.content()==null)throw bad("Invalid content version.");
  validate(input.content());
  String payload=input.content().toString();
  if(payload.length()>MAX_PAYLOAD)throw bad("Content is too large.");
  int changed=0;
  if(input.version()==0){
   try{changed=jdbc.update("INSERT INTO site_content(id,version,payload) VALUES(1,1,?)",payload);}
   catch(DuplicateKeyException ignored){}
  }else changed=jdbc.update("UPDATE site_content SET version=version+1,payload=? WHERE id=1 AND version=?",payload,input.version());
  if(changed!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"Content changed. Reload before publishing.");
  return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Snapshot(input.version()+1,input.content()));
 }
 private void keys(JsonNode n,String... allowed){
  if(!n.isObject())throw bad("Expected an object.");
  Set<String> set=Set.of(allowed);n.fieldNames().forEachRemaining(k->{if(!set.contains(k))throw bad("Unexpected field: "+k);});
 }
 private String str(JsonNode n,String key,int max,boolean required){
  JsonNode v=n.path(key);if(!v.isTextual()||v.asText().length()>max||(required&&v.asText().isBlank()))throw bad("Invalid "+key+".");return v.asText();
 }
 private void lines(JsonNode n,String key){
  JsonNode a=n.path(key);if(!a.isArray()||a.size()>20)throw bad("Invalid "+key+".");
  for(JsonNode v:a)if(!v.isTextual()||v.asText().isBlank()||v.asText().length()>200)throw bad("Invalid list item.");
 }
 private JsonNode list(JsonNode n,String key){JsonNode a=n.path(key);if(!a.isArray()||a.size()>40)throw bad("Invalid "+key+" list.");return a;}
 private String slug(JsonNode n,Set<String> seen){String s=str(n,"slug",80,true);if(!s.matches("[a-z0-9]+(-[a-z0-9]+)*")||!seen.add(s))throw bad("Invalid or duplicate slug.");return s;}
 private void https(String value){try{URI u=URI.create(value);if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null)throw new IllegalArgumentException();}catch(IllegalArgumentException e){throw bad("Use a valid HTTPS URL.");}}
 private void image(String value){
  if(value.isEmpty()||value.matches("/projects/[a-z0-9-]+[.]webp"))return;
  if(value.startsWith("data:image/webp;base64,")){
   try{byte[] b=Base64.getDecoder().decode(value.substring("data:image/webp;base64,".length()));if(b.length>250_000||b.length<12||b[0]!='R'||b[1]!='I'||b[2]!='F'||b[3]!='F'||b[8]!='W'||b[9]!='E'||b[10]!='B'||b[11]!='P')throw new IllegalArgumentException();}
   catch(IllegalArgumentException e){throw bad("Invalid or oversized WebP screenshot.");}return;
  }
  https(value);
 }
 void validate(JsonNode n){
  if(n.toString().length()>MAX_PAYLOAD)throw bad("Content is too large.");
  keys(n,"services","plans","demos","projects","testimonials","industryPackages","liveDemos");
  Set<String> seen=new HashSet<>();
  for(JsonNode v:list(n,"services")){keys(v,"slug","title","tag","desc","features");slug(v,seen);str(v,"title",150,true);str(v,"tag",100,true);str(v,"desc",1000,true);lines(v,"features");}
  seen.clear();
  for(JsonNode v:list(n,"plans")){keys(v,"name","price","desc","items");String name=str(v,"name",100,true);if(!seen.add(name.toLowerCase(Locale.ROOT)))throw bad("Duplicate plan name.");if(!str(v,"price",20,true).matches("[0-9]+(,[0-9]+)*([.][0-9]{1,2})?"))throw bad("Invalid price.");str(v,"desc",1000,true);lines(v,"items");}
  seen.clear();
  for(JsonNode v:list(n,"demos")){keys(v,"slug","name","category","label","headline","text","color","ink","offerings");slug(v,seen);for(String k:List.of("name","category","label","headline"))str(v,k,180,true);str(v,"text",1000,true);for(String k:List.of("color","ink"))if(!str(v,k,7,true).matches("#[0-9a-fA-F]{6}"))throw bad("Invalid color.");lines(v,"offerings");}
  seen.clear();
  for(JsonNode v:list(n,"projects")){keys(v,"slug","name","domain","theme","alt","image","category");slug(v,seen);if(v.has("category")&&!Set.of("business","personal","other").contains(str(v,"category",20,true)))throw bad("Invalid project category.");str(v,"name",150,true);String domain=str(v,"domain",254,true);if(!domain.matches("[a-zA-Z0-9.-]+[.][a-zA-Z]{2,63}"))throw bad("Use a domain without https or path.");https("https://"+domain);if(!Set.of("medicine","tag","cv","generic").contains(str(v,"theme",20,true)))throw bad("Invalid theme.");str(v,"alt",250,true);image(str(v,"image",350000,false));}
  seen.clear();
  if(n.has("industryPackages"))for(JsonNode v:list(n,"industryPackages")){keys(v,"slug","name","price","desc","items");slug(v,seen);str(v,"name",150,true);if(!str(v,"price",20,true).matches("[0-9]+(,[0-9]+)*([.][0-9]{1,2})?"))throw bad("Invalid industry price.");str(v,"desc",1000,true);lines(v,"items");}
  seen.clear();
  if(n.has("liveDemos"))for(JsonNode v:list(n,"liveDemos")){keys(v,"slug","name","category","text","url","alt","image");slug(v,seen);str(v,"name",150,true);str(v,"category",100,true);str(v,"text",1000,true);https(str(v,"url",1000,true));str(v,"alt",250,true);image(str(v,"image",350000,false));}
  for(JsonNode v:list(n,"testimonials")){keys(v,"name","business","quote");str(v,"name",100,true);str(v,"business",150,true);str(v,"quote",1000,true);}
 }
}
