package in.adwebtechsolutions.agency;
import jakarta.persistence.*;
import java.time.Instant;
@Entity @Table(name="enquiries")
public class Enquiry {
@Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
@Column(nullable=false,length=100) private String name;
@Column(nullable=false,length=254) private String email;
@Column(nullable=false,length=150) private String businessName;
@Column(nullable=false,length=2000) private String message;
@Column(nullable=false) private Instant createdAt;
@Enumerated(EnumType.STRING) @Column(nullable=false,length=24) private LeadStatus status=LeadStatus.NEW;
@Column(nullable=false,length=4000) private String notes="";
private java.time.LocalDate followUpDate;
protected Enquiry(){}
public Enquiry(EnquiryRequest r){name=r.name().strip();email=r.email().strip();businessName=r.businessName().strip();message=r.message().strip();createdAt=Instant.now();}
public Long getId(){return id;}
public String getName(){return name;}
public String getEmail(){return email;}
public String getBusinessName(){return businessName;}
public String getMessage(){return message;}
public Instant getCreatedAt(){return createdAt;}
public LeadStatus getStatus(){return status;}
public String getNotes(){return notes;}
public java.time.LocalDate getFollowUpDate(){return followUpDate;}
public void updateLead(LeadStatus status,String notes,java.time.LocalDate followUpDate){this.status=status;this.notes=notes==null?"":notes.strip();this.followUpDate=followUpDate;}
}