package in.adwebtechsolutions.agency;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
@Service
public class AdminAuthService {
 private final String username,email,hash;
 private final boolean enabled;
 private final JwtEncoder encoder;
 private final BCryptPasswordEncoder bcrypt=new BCryptPasswordEncoder(12);
 private long windowStart=System.nanoTime(); private int attempts=0;
 public AdminAuthService(@Value("${ADMIN_USERNAME:}") String username,@Value("${ADMIN_EMAIL:}") String email,
 @Value("${ADMIN_PASSWORD:}") String password,@Value("${ADMIN_JWT_SECRET:}") String secret,JwtEncoder encoder){
  this.username=username.strip();this.email=email.strip();this.encoder=encoder;
  boolean validPassword=password.length()>=12&&password.getBytes(StandardCharsets.UTF_8).length<=72;
  enabled=!this.username.isBlank()&&!this.email.isBlank()&&validPassword&&!secret.isBlank();
  hash=bcrypt.encode(enabled?password:"not-a-configured-admin-password");
 }
 private synchronized void checkLimit(){
  long now=System.nanoTime();if(now-windowStart>=60_000_000_000L){windowStart=now;attempts=0;}
  if(attempts>=10)throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Try again shortly.");
  attempts++;
 }
 public String login(String identifier,String password){
  if(!enabled)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Admin access is not configured.");
  checkLimit();
  boolean matches=password.getBytes(StandardCharsets.UTF_8).length<=72&&bcrypt.matches(password,hash);
  boolean identity=username.equalsIgnoreCase(identifier.strip())||email.equalsIgnoreCase(identifier.strip());
  if(!matches||!identity)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid credentials.");
  Instant now=Instant.now();
  JwtClaimsSet claims=JwtClaimsSet.builder().issuer(SecurityConfig.ISSUER).subject(username)
    .issuedAt(now).expiresAt(now.plusSeconds(1800)).claim("scope","admin").build();
  return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
 }
}