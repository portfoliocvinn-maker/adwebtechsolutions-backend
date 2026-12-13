package in.adwebtechsolutions.agency;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.Locale;
import jakarta.validation.constraints.NotNull;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.util.List;
import java.util.Map;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api/admin")
public class AdminController {
 private final AdminAuthService auth;
 private final EnquiryRepository repository;
 public AdminController(AdminAuthService auth,EnquiryRepository repository){this.auth=auth;this.repository=repository;}
 public record LoginRequest(@NotBlank @Size(max=254) String identifier,@NotBlank @Size(max=72) String password){}
 public record EnquiryItem(Long id,String name,String email,String businessName,String message,Instant createdAt,LeadStatus status,String notes,LocalDate followUpDate){
  static EnquiryItem from(Enquiry e){return new EnquiryItem(e.getId(),e.getName(),e.getEmail(),e.getBusinessName(),e.getMessage(),e.getCreatedAt(),e.getStatus(),e.getNotes(),e.getFollowUpDate());}
 }
 public record EnquiryPage(List<EnquiryItem> items,long total,int pages){}
 @PostMapping("/login") public Map<String,Object> login(@Valid @RequestBody LoginRequest request){
  return Map.of("token",auth.login(request.identifier(),request.password()),"expiresIn",1800);
 }
 @GetMapping("/enquiries") public EnquiryPage enquiries(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="") String q,@RequestParam(required=false) LeadStatus status){
  if(page<0||page>10000||q.length()>150)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid page.");
  String search=q.strip().toLowerCase(Locale.ROOT);
  Specification<Enquiry> spec=(root,query,cb)->{
   Predicate predicate=cb.conjunction();
   if(status!=null)predicate=cb.and(predicate,cb.equal(root.get("status"),status));
   if(!search.isEmpty())predicate=cb.and(predicate,cb.or(
    cb.gt(cb.locate(cb.lower(root.<String>get("name")),search),0),
    cb.gt(cb.locate(cb.lower(root.<String>get("email")),search),0),
    cb.gt(cb.locate(cb.lower(root.<String>get("businessName")),search),0)));
   return predicate;
  };
  var result=repository.findAll(spec,PageRequest.of(page,20,Sort.by(Sort.Direction.DESC,"createdAt","id")));
  return new EnquiryPage(result.getContent().stream().map(EnquiryItem::from).toList(),result.getTotalElements(),result.getTotalPages());
 }
 public record LeadUpdate(@NotNull LeadStatus status,@Size(max=4000) String notes,LocalDate followUpDate){}
 public record Overview(long total,Map<LeadStatus,Long> counts,List<EnquiryItem> recent){}
 @GetMapping("/overview")
 @Transactional(readOnly=true)
 public Overview overview(){
  Map<LeadStatus,Long> counts=new EnumMap<>(LeadStatus.class);
  for(LeadStatus status:LeadStatus.values())counts.put(status,repository.countByStatus(status));
  long total=counts.values().stream().mapToLong(Long::longValue).sum();
  var recent=repository.findAll(PageRequest.of(0,5,Sort.by(Sort.Direction.DESC,"createdAt","id")));
  return new Overview(total,counts,recent.getContent().stream().map(EnquiryItem::from).toList());
 }
 @PostMapping("/enquiries/{id}/lead")
 @Transactional
 public EnquiryItem updateLead(@PathVariable Long id,@Valid @RequestBody LeadUpdate update){
  Enquiry e=repository.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Enquiry not found."));
  e.updateLead(update.status(),update.notes(),update.followUpDate());
  return EnquiryItem.from(e);
 }
}