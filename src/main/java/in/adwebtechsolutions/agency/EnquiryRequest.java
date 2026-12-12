package in.adwebtechsolutions.agency;
import jakarta.validation.constraints.*;
public record EnquiryRequest(@NotBlank @Size(max=100) String name,@NotBlank @Email @Size(max=254) String email,@NotBlank @Size(max=150) String businessName,@NotBlank @Size(max=2000) String message){}