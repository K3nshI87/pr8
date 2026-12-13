package ru.mirea;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;
@RestControllerAdvice public class Errors {
 @ExceptionHandler(ResponseStatusException.class) Mono<ResponseEntity<ProblemDetail>> error(ResponseStatusException e){return Mono.just(ResponseEntity.status(e.getStatusCode()).body(ProblemDetail.forStatusAndDetail(e.getStatusCode(),e.getReason()==null?"Request rejected":e.getReason())));}
}
