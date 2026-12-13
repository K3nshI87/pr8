package ru.mirea;
import java.time.Duration;
import java.net.URI;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.beans.factory.annotation.Value;
import reactor.core.publisher.*;
@RestController public class SystemStatus {
 private final WebClient web=WebClient.create();private final String marker,user,password;
 public SystemStatus(@Value("${app.config-marker}")String marker,@Value("${BROKER_USER:delivery}")String user,@Value("${BROKER_PASSWORD:local-broker-password}")String password){this.marker=marker;this.user=user;this.password=password;}
 @GetMapping("/api/system") public Mono<Map<String,Object>> status(){
  var urls=Map.of("supplier","http://supplier-service:8080","order","http://order-service:8080","delivery","http://delivery-service:8080","discovery","http://discovery-server:8761","config","http://config-server:8888","auth","http://auth-server:9000");
  var services=Flux.fromIterable(urls.entrySet()).flatMap(e->web.get().uri(e.getValue()+"/actuator/health").retrieve().bodyToMono(Map.class).map(body->Map.entry(e.getKey(),body.getOrDefault("status","UNKNOWN").toString())).timeout(Duration.ofSeconds(2)).onErrorReturn(Map.entry(e.getKey(),"DOWN"))).collectMap(Map.Entry::getKey,Map.Entry::getValue);
  var git=web.get().uri("http://config-server:8888/gateway/default").retrieve().bodyToMono(Map.class).map(b->String.valueOf(b.get("version"))).timeout(Duration.ofSeconds(3)).onErrorReturn("unavailable");
  return Mono.zip(services,git).map(t->Map.<String,Object>of("services",t.getT1(),"configurationSource",marker,"configGitCommit",t.getT2(),"discovery","Eureka + Spring Cloud LoadBalancer"));
 }
 @GetMapping("/api/broker") public Mono<Map<String,Object>> broker(){return web.get().uri(URI.create("http://rabbitmq:15672/api/queues/%2F/delivery.orders"))
  .headers(h->h.setBasicAuth(user,password)).retrieve().bodyToMono(Map.class).map(b->Map.<String,Object>of("broker","RabbitMQ","exchange","orders.events","routingKey","order.created","queue",b.get("name"),"messagesReady",b.getOrDefault("messages_ready",0),"unacknowledged",b.getOrDefault("messages_unacknowledged",0),"consumers",b.getOrDefault("consumers",0),"messageStats",b.getOrDefault("message_stats",Map.of())))
  .timeout(Duration.ofSeconds(3));}
 @GetMapping("/api/discovery") public Mono<Map> discovery(){return web.get().uri("http://discovery-server:8761/eureka/apps").accept(org.springframework.http.MediaType.APPLICATION_JSON).retrieve().bodyToMono(Map.class).timeout(Duration.ofSeconds(3));}
}
