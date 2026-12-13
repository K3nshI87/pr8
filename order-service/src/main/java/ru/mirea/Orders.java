package ru.mirea;
import java.math.BigDecimal;
import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import org.springframework.web.server.ResponseStatusException;
import org.slf4j.*;
import ru.mirea.contracts.Models.OrderCreated;
@RestController @RequestMapping("/api/orders") public class Orders {
 public record Create(@Positive long productId,@Min(1)@Max(1000)int quantity,@NotBlank@Size(max=120)String customer,@NotBlank@Size(max=250)String address){}
 public record View(UUID id,long productId,int quantity,String customer,String address,BigDecimal total,String status,String requestId){}
 private final JdbcTemplate db;private final TransactionTemplate tx;private final Availability catalog;private final ObjectMapper json;
 public Orders(JdbcTemplate db,TransactionTemplate tx,Availability catalog,ObjectMapper json){this.db=db;this.tx=tx;this.catalog=catalog;this.json=json;}
 private org.springframework.jdbc.core.RowMapper<View> mapper(){return (rs,n)->new View(UUID.fromString(rs.getString("id")),rs.getLong("product_id"),rs.getInt("quantity"),rs.getString("customer"),rs.getString("address"),rs.getBigDecimal("total"),rs.getString("status"),rs.getString("request_id"));}
 @PostMapping @ResponseStatus(HttpStatus.CREATED) public View create(@Valid@RequestBody Create input){
  var product=catalog.check(input.productId(),input.quantity());UUID id=UUID.randomUUID();String trace=MDC.get("requestId");BigDecimal total=product.price().multiply(BigDecimal.valueOf(input.quantity()));
  var event=new OrderCreated(UUID.randomUUID(),id,input.customer(),input.address(),total,trace);
  final String payload;try{payload=json.writeValueAsString(event);}catch(Exception e){throw new IllegalStateException(e);}
  tx.executeWithoutResult(status->{
   db.update("INSERT INTO orders(id,product_id,quantity,customer,address,total,status,request_id) VALUES(?,?,?,?,?,?,'CREATED',?)",id,input.productId(),input.quantity(),input.customer(),input.address(),total,trace);
   db.update("INSERT INTO outbox(event_id,order_id,payload,request_id) VALUES(?,?,?,?)",event.eventId(),id,payload,trace);
  });
  LoggerFactory.getLogger(Orders.class).info("ORDER_CREATED order={} event={} outbox=PENDING",id,event.eventId());return get(id);
 }
 @GetMapping public List<View> list(){return db.query("SELECT * FROM orders ORDER BY created_at DESC LIMIT 100",mapper());}
 @GetMapping("/{id}") public View get(@PathVariable UUID id){return db.query("SELECT * FROM orders WHERE id=?",mapper(),id).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Order not found"));}
 @PostMapping("/{id}/replay") @ResponseStatus(HttpStatus.ACCEPTED) public Map<String,Object> replay(@PathVariable UUID id){get(id);db.update("UPDATE outbox SET sent=FALSE WHERE order_id=?",id);return Map.of("orderId",id,"message","Same eventId queued for replay");}
 @GetMapping("/resilience") public Map<String,Object> resilience(){return Map.of("supplierCircuit",catalog.state(),"readAttempts",2,"connectTimeoutMs",500,"readTimeoutMs",900);}
 @GetMapping("/{id}/outbox") public List<Map<String,Object>> outbox(@PathVariable UUID id){get(id);return db.queryForList("SELECT event_id,order_id,request_id,sent,attempts FROM outbox WHERE order_id=?",id);}
}
