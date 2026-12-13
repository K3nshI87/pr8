package ru.mirea;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.*;
import reactor.core.publisher.Mono;
import org.slf4j.LoggerFactory;
@Component @Order(Ordered.HIGHEST_PRECEDENCE) public class TraceWebFilter implements WebFilter {
 private final String instance;public TraceWebFilter(@Value("${app.instance}")String instance){this.instance=instance;}
 public Mono<Void> filter(ServerWebExchange exchange,WebFilterChain chain){
   String header=exchange.getRequest().getHeaders().getFirst("X-Request-ID");String trace=header!=null&&header.matches("[A-Za-z0-9._-]{1,80}")?header:UUID.randomUUID().toString();
   exchange.getResponse().getHeaders().set("X-Request-ID",trace);exchange.getResponse().getHeaders().set("X-Instance-ID",instance);
   var next=exchange.mutate().request(r->r.headers(h->h.set("X-Request-ID",trace))).build();
   return chain.filter(next).doFinally(signal->{if(exchange.getRequest().getPath().value().startsWith("/api/"))LoggerFactory.getLogger(TraceWebFilter.class).info("requestId={} {} {} status={} instance={}",trace,exchange.getRequest().getMethod(),exchange.getRequest().getPath(),exchange.getResponse().getStatusCode(),instance);});
 }
}
