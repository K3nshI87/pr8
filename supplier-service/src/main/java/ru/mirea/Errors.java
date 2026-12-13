package ru.mirea;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.MDC;
@RestControllerAdvice public class Errors {
 @ExceptionHandler(ResponseStatusException.class) ResponseEntity<ProblemDetail> error(ResponseStatusException e) {
   var p=ProblemDetail.forStatusAndDetail(e.getStatusCode(),e.getReason()==null?"Request rejected":e.getReason());p.setProperty("requestId",MDC.get("requestId"));return ResponseEntity.status(e.getStatusCode()).body(p);
 }
}
