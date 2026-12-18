package in.adwebtechsolutions.agency;

import jakarta.validation.constraints.*;

public record EnquiryRequest(
    @NotBlank @Size(max=100) String name,
    @NotBlank @Email @Size(max=254) String email,
    @NotBlank @Size(max=150) String businessName,
    @NotBlank @Size(max=2000) String message,
    @Pattern(regexp="^\\+?[0-9]{7,15}$", message="Enter a valid phone number with 7 to 15 digits.") String phone,
    @Pattern(regexp="EMAIL|PHONE", message="Choose email or phone.") String preferredContact,
    @Pattern(regexp="RETAIL|RESTAURANT|FITNESS|HEALTHCARE|SALON|PROFESSIONAL|OTHER") String businessCategory,
    @Pattern(regexp="NEW_WEBSITE|REDESIGN|WEB_APP|SUPPORT|UNSURE") String projectType,
    @Pattern(regexp="UNDER_5000|FROM_5000_TO_10000|FROM_10000_TO_25000|ABOVE_25000|UNSURE") String budgetRange,
    @Pattern(regexp="SEARCH|SOCIAL|REFERRAL|DIRECT|OTHER") String leadSource) {
    // Preserve compatibility with existing integrations and legacy tests.
    public EnquiryRequest(String name, String email, String businessName, String message) {
        this(name,email,businessName,message,null,null,null,null,null,null);
    }

    @AssertTrue(message="A phone number is required when phone is the preferred contact method.")
    public boolean isContactMethodValid() {
        return !"PHONE".equals(preferredContact) || (phone != null && !phone.isBlank());
    }
}
