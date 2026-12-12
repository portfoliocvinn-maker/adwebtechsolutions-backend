package in.adwebtechsolutions.agency;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
public class EnquiryService {
 private final EnquiryRepository repository;
 public EnquiryService(EnquiryRepository repository){this.repository=repository;}
 @Transactional
 public Long create(EnquiryRequest request){return repository.save(new Enquiry(request)).getId();}
}