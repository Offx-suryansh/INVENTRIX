package com.inventrix;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestControllerAdvice
public class ApiExceptionHandler {
 @ExceptionHandler(ResponseStatusException.class)
 public ResponseEntity<Map<String,String>> status(ResponseStatusException e){ return ResponseEntity.status(e.getStatusCode()).body(Map.of("error",e.getReason()==null?"Request failed":e.getReason())); }
 @ExceptionHandler(DuplicateKeyException.class)
 public ResponseEntity<Map<String,String>> duplicate(DuplicateKeyException e){ return ResponseEntity.badRequest().body(Map.of("error","A record with this unique value already exists (for example, SKU or category name).")); }
 @ExceptionHandler(Exception.class)
 public ResponseEntity<Map<String,String>> other(Exception e){ return ResponseEntity.status(500).body(Map.of("error","Something went wrong. Check the application logs for details.")); }
}
