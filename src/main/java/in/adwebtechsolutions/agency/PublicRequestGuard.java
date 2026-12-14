package in.adwebtechsolutions.agency;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.ByteArrayInputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Per-instance request budgets for public JSON write endpoints.
 * Independent of client-supplied IP headers; no unbounded per-client state.
 */
final class PublicRequestGuard extends OncePerRequestFilter {
 static final int MAX_BODY=32*1024;
 private static final long WINDOW=60_000_000_000L;
 private static final Map<String,Integer> LIMITS=Map.of(
  "/api/enquiries",60,
  "/api/assistant",120,
  "/api/admin/login",20,
  "/api/customer/login",60,
  "/api/customer/activate",60);
 private record Window(long started,int used){}
 private final Map<String,Window> windows=new HashMap<>();
 private final LongSupplier clock;
 PublicRequestGuard(){this(System::nanoTime);}
 PublicRequestGuard(LongSupplier clock){this.clock=clock;}
 private String path(HttpServletRequest r){return r.getRequestURI().substring(r.getContextPath().length());}
 @Override protected boolean shouldNotFilter(HttpServletRequest r){return !"POST".equals(r.getMethod())||!LIMITS.containsKey(path(r));}
 private synchronized boolean reserve(String path){
  long now=clock.getAsLong();
  Window w=windows.get(path);
  if(w==null||now-w.started()>=WINDOW)w=new Window(now,0);
  if(w.used()>=LIMITS.get(path))return false;
  windows.put(path,new Window(w.started(),w.used()+1));
  return true;
 }
 private void reject(HttpServletResponse res,int status,String message)throws IOException{
  res.setStatus(status);res.setContentType("application/json");res.setCharacterEncoding("UTF-8");
  res.setHeader("Cache-Control","no-store");
  if(status==429)res.setHeader("Retry-After","60");
  res.getWriter().write("{\"message\":\""+message+"\"}");
 }
 @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)throws ServletException,IOException{
  if(!reserve(path(req))){reject(res,429,"Too many requests. Please try again shortly.");return;}
  if(req.getContentLengthLong()>MAX_BODY){reject(res,413,"Request body is too large.");return;}
  byte[] body=req.getInputStream().readNBytes(MAX_BODY+1);
  if(body.length>MAX_BODY){reject(res,413,"Request body is too large.");return;}
  chain.doFilter(new HttpServletRequestWrapper(req){
   @Override public int getContentLength(){return body.length;}
   @Override public long getContentLengthLong(){return body.length;}
   @Override public ServletInputStream getInputStream(){
    var in=new ByteArrayInputStream(body);
    return new ServletInputStream(){
     @Override public int read(){return in.read();}
     @Override public int read(byte[] b,int off,int len){return in.read(b,off,len);}
     @Override public boolean isFinished(){return in.available()==0;}
     @Override public boolean isReady(){return true;}
     @Override public void setReadListener(ReadListener listener){throw new IllegalStateException("Only synchronous JSON requests are supported.");}
    };
   }
   @Override public BufferedReader getReader(){return new BufferedReader(new InputStreamReader(getInputStream(),StandardCharsets.UTF_8));}
  },res);
 }
}
