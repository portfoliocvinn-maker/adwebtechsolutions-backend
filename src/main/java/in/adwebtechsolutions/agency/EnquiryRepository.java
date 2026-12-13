package in.adwebtechsolutions.agency;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
public interface EnquiryRepository extends JpaRepository<Enquiry,Long>,JpaSpecificationExecutor<Enquiry>{
 long countByStatus(LeadStatus status);
}