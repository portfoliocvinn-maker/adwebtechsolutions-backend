package in.adwebtechsolutions.agency;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
@RestControllerAdvice
public class ApiExceptionHandler {
 @ExceptionHandler(MethodArgumentNotValidException.class)
 @ResponseStatus(HttpStatus.BAD_REQUEST)
 public Map<String,Object> validation(MethodArgumentNotValidException ex){
  Map<String,String> fields=new LinkedHashMap<>();
  ex.getBindingResult().getFieldErrors().forEach(error->fields.putIfAbsent(error.getField(),error.getDefaultMessage()));
  return Map.of("message","Please check the information you entered.","fields",fields);
 }
 @ExceptionHandler(HttpMessageNotReadableException.class)
 @ResponseStatus(HttpStatus.BAD_REQUEST)
 public Map<String,String> malformed(){return Map.of("message","Invalid request body.");}
}