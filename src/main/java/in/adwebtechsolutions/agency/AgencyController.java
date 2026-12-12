package in.adwebtechsolutions.agency;
import java.util.Map;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api")
public class AgencyController {
private final EnquiryRepository repository;
public AgencyController(EnquiryRepository repository){this.repository=repository;}
@GetMapping("/health") public Map<String,String> health(){return Map.of("status","UP");}
@PostMapping("/enquiries") @ResponseStatus(HttpStatus.CREATED)
public Map<String,Long> create(@Valid @RequestBody EnquiryRequest request){return Map.of("id",repository.save(new Enquiry(request)).getId());}
}