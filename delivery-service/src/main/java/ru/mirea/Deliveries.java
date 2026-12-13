package ru.mirea;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.*;
import org.springframework.http.codec.ServerSentEvent;
import org.slf4j.*;
import reactor.core.publisher.*;
import reactor.core.scheduler.Schedulers;
@RestController @RequestMapping("/api/deliveries") public class Deliveries {
 public enum Status{CREATED,ACCEPTED,IN_TRANSIT,DELIVERED,CANCELLED}
 public record Update(@NotNull Status status){}
 public record View(UUID orderId,String customer,String address,BigDecimal price,String status,String requestId,String instanceId){}
 public record Event(long id,UUID orderId,String status,Instant occurredAt,String requestId,String instanceId){}
 private final JdbcTemplate db;private final TransactionTemplate tx;private final String instance;
 public Deliveries(JdbcTemplate db,TransactionTemplate tx,@Value("${app.instance}")String instance){this.db=db;this.tx=tx;this.instance=instance;}
 private org.springframework.jdbc.core.RowMapper<View> mapper(){return(rs,n)->new View(UUID.fromString(rs.getString("order_id")),rs.getString("customer"),rs.getString("address"),rs.getBigDecimal("price"),rs.getString("status"),rs.getString("request_id"),instance);}
 private View lookup(UUID id){return db.query("SELECT * FROM deliveries WHERE order_id=?",mapper(),id).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Delivery not found (event may still be queued)"));}
 private <T> Mono<T> io(java.util.concurrent.Callable<T> action){return Mono.fromCallable(action).subscribeOn(Schedulers.boundedElastic());}
 @GetMapping public Flux<View> list(){return io(()->db.query("SELECT * FROM deliveries ORDER BY created_at DESC LIMIT 100",mapper())).flatMapMany(Flux::fromIterable);}
 @GetMapping("/{id}") public Mono<View> get(@PathVariable UUID id){return io(()->lookup(id));}
 public static boolean allowed(Status from,Status to){return switch(from){case CREATED->to==Status.ACCEPTED||to==Status.CANCELLED;case ACCEPTED->to==Status.IN_TRANSIT||to==Status.CANCELLED;case IN_TRANSIT->to==Status.DELIVERED;default->false;};}
 @PutMapping("/{id}") public Mono<View> update(@PathVariable UUID id,@Valid@RequestBody Update input,@RequestHeader("X-Request-ID")String trace){
  return io(()->tx.execute(transaction->{
   var rows=db.queryForList("SELECT status FROM deliveries WHERE order_id=? FOR UPDATE",id);
   if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Delivery not found");
   var previous=Status.valueOf(rows.get(0).get("status").toString());
   if(!allowed(previous,input.status()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Invalid delivery transition");
   db.update("UPDATE deliveries SET status=? WHERE order_id=?",input.status().name(),id);
   db.update("INSERT INTO delivery_events(order_id,status,request_id,instance_id) VALUES(?,?,?,?)",id,input.status().name(),trace,instance);
   LoggerFactory.getLogger(Deliveries.class).info("requestId={} DELIVERY_STATUS order={} {}->{} instance={}",trace,id,previous,input.status(),instance);
   return lookup(id);
  }));
 }
 @GetMapping("/audit") public Mono<List<Map<String,Object>>> audit(@RequestParam String requestId){return io(()->db.queryForList("SELECT * FROM consumer_audit WHERE request_id=? ORDER BY id",requestId));}
 @GetMapping(value="/{id}/events",produces=MediaType.TEXT_EVENT_STREAM_VALUE)
 public Flux<ServerSentEvent<Event>> events(@PathVariable UUID id,@RequestHeader(value="Last-Event-ID",defaultValue="0")long after){
  return get(id).flatMapMany(d->Flux.defer(()->{
   var cursor=new AtomicLong(after);
   return Flux.interval(Duration.ZERO,Duration.ofMillis(350))
    .concatMap(tick->io(()->db.query("SELECT * FROM delivery_events WHERE order_id=? AND id>? ORDER BY id",(rs,n)->new Event(rs.getLong("id"),id,rs.getString("status"),rs.getTimestamp("occurred_at").toInstant(),rs.getString("request_id"),rs.getString("instance_id")),id,cursor.get())))
    .flatMapIterable(list->list).doOnNext(e->cursor.set(e.id()))
    .takeUntil(e->e.status().equals("DELIVERED")||e.status().equals("CANCELLED"))
    .map(e->ServerSentEvent.<Event>builder(e).id(Long.toString(e.id())).event("delivery-status").build());
  }));
 }
}
