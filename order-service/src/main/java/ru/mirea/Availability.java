package ru.mirea;
import java.time.Duration;
import java.util.function.Supplier;
import feign.*;
import io.github.resilience4j.circuitbreaker.*;
import io.github.resilience4j.retry.*;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.*;
import ru.mirea.contracts.Models.Product;
@Service public class Availability {
 private final SupplierClient client;
 private final CircuitBreaker breaker=CircuitBreaker.of("supplier",CircuitBreakerConfig.custom()
  .slidingWindowSize(4).minimumNumberOfCalls(4).failureRateThreshold(50)
  .waitDurationInOpenState(Duration.ofSeconds(8)).permittedNumberOfCallsInHalfOpenState(2)
  .recordException(Availability::transientFailure).build());
 private final Retry retry=Retry.of("supplier-read",RetryConfig.custom().maxAttempts(2).waitDuration(Duration.ofMillis(150))
  .retryOnException(Availability::transientFailure).build());
 private static boolean transientFailure(Throwable e){return e instanceof RetryableException || (e instanceof FeignException f && f.status()>=500);}
 public Availability(SupplierClient client){this.client=client;retry.getEventPublisher().onRetry(e->LoggerFactory.getLogger(Availability.class).warn("SUPPLIER_RETRY attempt={}",e.getNumberOfRetryAttempts()+1));}
 public Product check(long product,int quantity){
  Supplier<Product> read=()->{LoggerFactory.getLogger(Availability.class).info("SUPPLIER_HTTP product={} quantity={}",product,quantity);return client.check(product,quantity);};
  try{return CircuitBreaker.decorateSupplier(breaker,Retry.decorateSupplier(retry,read)).get();}
  catch(FeignException e){if(e.status()==404)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Product not found");if(e.status()==409)throw new ResponseStatusException(HttpStatus.CONFLICT,"Insufficient stock");throw unavailable();}
  catch(CallNotPermittedException e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Supplier circuit is OPEN; retry later");}
 }
 private ResponseStatusException unavailable(){return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Supplier temporarily unavailable (bounded timeout and retry)");}
 public String state(){return breaker.getState().name();}
}
