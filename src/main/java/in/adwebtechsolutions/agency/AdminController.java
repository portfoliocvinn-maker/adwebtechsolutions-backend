package in.adwebtechsolutions.agency;
import java.time.Instant;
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
 public record EnquiryItem(Long id,String name,String email,String businessName,String message,Instant createdAt){
  static EnquiryItem from(Enquiry e){return new EnquiryItem(e.getId(),e.getName(),e.getEmail(),e.getBusinessName(),e.getMessage(),e.getCreatedAt());}
 }
 public record EnquiryPage(List<EnquiryItem> items,long total,int pages){}
 @PostMapping("/login") public Map<String,Object> login(@Valid @RequestBody LoginRequest request){
  return Map.of("token",auth.login(request.identifier(),request.password()),"expiresIn",1800);
 }
 @GetMapping("/enquiries") public EnquiryPage enquiries(@RequestParam(defaultValue="0") int page){
  if(page<0||page>10000)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid page.");
  var result=repository.findAll(PageRequest.of(page,20,Sort.by(Sort.Direction.DESC,"createdAt","id")));
  return new EnquiryPage(result.getContent().stream().map(EnquiryItem::from).toList(),result.getTotalElements(),result.getTotalPages());
 }
}