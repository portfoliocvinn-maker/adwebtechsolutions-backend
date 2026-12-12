package in.adwebtechsolutions.agency;
import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api")
public class AgencyController {
 private final EnquiryService service;
 public AgencyController(EnquiryService service){this.service=service;}
 @GetMapping("/health") public Map<String,String> health(){return Map.of("status","UP");}
 @PostMapping("/enquiries") @ResponseStatus(HttpStatus.CREATED)
 public Map<String,Long> create(@Valid @RequestBody EnquiryRequest request){return Map.of("id",service.create(request));}
}