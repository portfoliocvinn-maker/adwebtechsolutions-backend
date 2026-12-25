package in.adwebtechsolutions.agency;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.sql.PreparedStatement;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** An explicit owner-only handoff; never changes sales stage or invites a customer. */
@RestController
@RequestMapping("/api/admin/enquiries/{enquiryId}/client-link")
public class LeadClientController {
    private final JdbcTemplate jdbc;

    public LeadClientController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record ClientMatch(long id, String businessName, String contactName, String email) {}
    public record LinkState(ClientMatch linked, List<ClientMatch> matches) {}
    public record LinkRequest(boolean createNew, @Positive Long clientId) {}
    private record Lead(String businessName, String name, String email, String phone) {}

    @GetMapping
    @Transactional(readOnly = true)
    public LinkState state(@PathVariable long enquiryId) {
        Lead lead = lead(enquiryId, false);
        ClientMatch linked = linked(enquiryId);
        return new LinkState(linked, linked == null ? matches(lead.email()) : List.of());
    }

    @PostMapping
    @Transactional
    public ClientMatch link(@PathVariable long enquiryId, @Valid @RequestBody LinkRequest request) {
        if (request.createNew() == (request.clientId() != null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose exactly one client action.");
        }
        // Serialize all conversions of this enquiry: a retry cannot create a second client.
        Lead lead = lead(enquiryId, true);
        ClientMatch existing = linked(enquiryId);
        if (existing != null) {
            if (request.createNew() || existing.id() == request.clientId()) return existing;
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Enquiry is already linked.");
        }
        List<ClientMatch> candidates = matches(lead.email());
        ClientMatch chosen;
        if (request.createNew()) {
            if (!candidates.isEmpty()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Review an existing client with the same email.");
            }
            var keys = new GeneratedKeyHolder();
            jdbc.update(connection -> {
                PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO clients(business_name,contact_name,email,phone,notes) VALUES(?,?,?,?,?)",
                    new String[]{"id"});
                statement.setString(1, lead.businessName());
                statement.setString(2, lead.name());
                statement.setString(3, lead.email());
                statement.setString(4, Objects.requireNonNullElse(lead.phone(), ""));
                statement.setString(5, "");
                return statement;
            }, keys);
            chosen = new ClientMatch(Objects.requireNonNull(keys.getKey()).longValue(),
                lead.businessName(), lead.name(), lead.email());
        } else {
            // Revalidate email match on the server rather than trusting browser results.
            chosen = jdbc.query("SELECT id,business_name,contact_name,email FROM clients WHERE id=? AND LOWER(TRIM(email))=LOWER(TRIM(?))",
                (r,n) -> new ClientMatch(r.getLong("id"),r.getString("business_name"),r.getString("contact_name"),r.getString("email")),
                request.clientId(), lead.email()).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,"Choose a matching client."));
        }
        jdbc.update("INSERT INTO enquiry_client_links(enquiry_id,client_id) VALUES(?,?)", enquiryId, chosen.id());
        return chosen;
    }

    private Lead lead(long id, boolean lock) {
        return jdbc.query("SELECT business_name,name,email,phone FROM enquiries WHERE id=?" + (lock ? " FOR UPDATE" : ""),
            (r,n) -> new Lead(r.getString("business_name"),r.getString("name"),r.getString("email"),r.getString("phone")), id)
            .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Enquiry not found."));
    }
    private List<ClientMatch> matches(String email) {
        return jdbc.query("SELECT id,business_name,contact_name,email FROM clients WHERE LOWER(TRIM(email))=LOWER(TRIM(?)) ORDER BY id DESC LIMIT 25",
            (r,n) -> new ClientMatch(r.getLong("id"),r.getString("business_name"),r.getString("contact_name"),r.getString("email")), email);
    }
    private ClientMatch linked(long enquiryId) {
        return jdbc.query("SELECT c.id,c.business_name,c.contact_name,c.email FROM enquiry_client_links l JOIN clients c ON c.id=l.client_id WHERE l.enquiry_id=?",
            (r,n) -> new ClientMatch(r.getLong("id"),r.getString("business_name"),r.getString("contact_name"),r.getString("email")), enquiryId)
            .stream().findFirst().orElse(null);
    }
}
