package in.adwebtechsolutions.agency;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static org.junit.jupiter.api.Assertions.*;

class PublicRequestGuardTest {
 private MockHttpServletRequest request(String path,byte[] body){
  var req=new MockHttpServletRequest("POST",path);req.setContent(body);req.setContentType("application/json");return req;
 }
 @Test void boundedBodiesAndReplay()throws Exception{
  var guard=new PublicRequestGuard();
  byte[] body="{\"question\":\"Website?\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
  var res=new MockHttpServletResponse();
  guard.doFilter(request("/api/assistant",body),res,(r,s)->assertArrayEquals(body,r.getInputStream().readAllBytes()));
  assertEquals(200,res.getStatus());
  var oversized=new MockHttpServletResponse();
  guard.doFilter(request("/api/assistant",new byte[PublicRequestGuard.MAX_BODY+1]),oversized,(r,s)->fail("Oversized request reached controller"));
  assertEquals(413,oversized.getStatus());
  assertEquals("no-store",oversized.getHeader("Cache-Control"));
 }
 @Test void rejectsOversizeEvenWithoutContentLength()throws Exception{
  var guard=new PublicRequestGuard();
  var req=new MockHttpServletRequest("POST","/api/enquiries"){
   @Override public long getContentLengthLong(){return -1L;}
   @Override public int getContentLength(){return -1;}
  };
  req.setContent(new byte[PublicRequestGuard.MAX_BODY+1]);var res=new MockHttpServletResponse();
  guard.doFilter(req,res,(r,s)->fail("Oversized request reached controller"));
  assertEquals(413,res.getStatus());
 }
 @Test void independentBudgetsAndReset()throws Exception{
  var clock=new AtomicLong(0);var guard=new PublicRequestGuard(clock::get);
  for(int i=0;i<60;i++){
   var res=new MockHttpServletResponse();
   guard.doFilter(request("/api/enquiries",new byte[0]),res,(r,s)->{});
   assertEquals(200,res.getStatus());
  }
  var limited=new MockHttpServletResponse();
  guard.doFilter(request("/api/enquiries",new byte[0]),limited,(r,s)->fail("Exceeded budget"));
  assertEquals(429,limited.getStatus());assertEquals("60",limited.getHeader("Retry-After"));
  var other=new MockHttpServletResponse();
  guard.doFilter(request("/api/assistant",new byte[0]),other,(r,s)->{});
  assertEquals(200,other.getStatus());
  clock.set(60_000_000_000L);
  var next=new MockHttpServletResponse();
  guard.doFilter(request("/api/enquiries",new byte[0]),next,(r,s)->{});
  assertEquals(200,next.getStatus());
 }
 @Test void adminCmsPayloadsAreNotSubjectToPublicBodyLimit()throws Exception{
  var guard=new PublicRequestGuard();var res=new MockHttpServletResponse();
  byte[] body=new byte[PublicRequestGuard.MAX_BODY+1];
  guard.doFilter(request("/api/admin/content",body),res,(r,s)->assertArrayEquals(body,r.getInputStream().readAllBytes()));
  assertEquals(200,res.getStatus());
 }
}
