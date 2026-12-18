package in.adwebtechsolutions.agency;
import java.security.SecureRandom;
import jakarta.servlet.DispatcherType;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.filter.CorsFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
@Configuration
public class SecurityConfig {
 static final String ISSUER="adwebtechsolutions-admin";
 @Bean SecretKey adminSigningKey(@Value("${ADMIN_JWT_SECRET:}") String value){
  byte[] bytes;
  if(value.isBlank()){bytes=new byte[32];new SecureRandom().nextBytes(bytes);}
  else{bytes=Base64.getDecoder().decode(value);if(bytes.length<32)throw new IllegalArgumentException("ADMIN_JWT_SECRET must be base64 for at least 32 random bytes");}
  return new SecretKeySpec(bytes,"HmacSHA256");
 }
 @Bean JwtEncoder jwtEncoder(SecretKey key){return new NimbusJwtEncoder(new ImmutableSecret<>(key));}
 @Bean JwtDecoder jwtDecoder(SecretKey key){
  NimbusJwtDecoder decoder=NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
  decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));return decoder;
 }
 @Bean SecurityFilterChain apiSecurity(HttpSecurity http) throws Exception{
  http.cors(Customizer.withDefaults()).csrf(csrf->csrf.disable())
   .addFilterAfter(new PublicRequestGuard(),CorsFilter.class)
   .headers(h->h.referrerPolicy(r->r.policy(ReferrerPolicy.NO_REFERRER)))
   .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
   .formLogin(f->f.disable()).httpBasic(b->b.disable())
   .authorizeHttpRequests(a->a.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll().requestMatchers(HttpMethod.OPTIONS,"/**").permitAll()
    .requestMatchers(HttpMethod.GET,"/api/webhooks/whatsapp").permitAll()
    .requestMatchers(HttpMethod.GET,"/api/health","/api/enquiries","/api/content","/api/assistant/status").permitAll()
    .requestMatchers(HttpMethod.POST,"/api/enquiries","/api/admin/login","/api/customer/login","/api/customer/activate","/api/assistant").permitAll()
    .requestMatchers("/api/admin/**").hasAuthority("SCOPE_admin")
    .requestMatchers("/api/customer/**").hasAuthority("SCOPE_customer")
    .anyRequest().denyAll())
   .oauth2ResourceServer(o->o.jwt(Customizer.withDefaults()));
  return http.build();
 }
}