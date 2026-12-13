package ru.mirea;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.stereotype.Component;
import org.slf4j.*;
import ru.mirea.contracts.Models.OrderCreated;
@Component public class Consumer {
 private final JdbcTemplate db;private final TransactionTemplate tx;private final String instance;
 public Consumer(JdbcTemplate db,TransactionTemplate tx,@Value("${app.instance}")String instance){this.db=db;this.tx=tx;this.instance=instance;}
 @RabbitListener(queues=Broker.QUEUE) public void receive(OrderCreated event){
  MDC.put("requestId",event.requestId());
  try{tx.executeWithoutResult(status->{
   int claimed=db.update("INSERT INTO processed_events(event_id,order_id) VALUES(?,?) ON CONFLICT DO NOTHING",event.eventId(),event.orderId());
   int inserted=claimed==0?0:db.update("INSERT INTO deliveries(order_id,origin_event_id,customer,address,price,status,request_id) VALUES(?,?,?,?,?,'CREATED',?) ON CONFLICT DO NOTHING",event.orderId(),event.eventId(),event.customer(),event.address(),event.price(),event.requestId());
   String outcome=inserted==1?"CREATED":"DUPLICATE_IGNORED";
   if(inserted==1)db.update("INSERT INTO delivery_events(order_id,status,request_id,instance_id) VALUES(?,'CREATED',?,?)",event.orderId(),event.requestId(),instance);
   db.update("INSERT INTO consumer_audit(event_id,order_id,request_id,outcome,instance_id) VALUES(?,?,?,?,?)",event.eventId(),event.orderId(),event.requestId(),outcome,instance);
   LoggerFactory.getLogger(Consumer.class).info("BROKER_RECEIVED event={} order={} outcome={} instance={}",event.eventId(),event.orderId(),outcome,instance);
  });}finally{MDC.remove("requestId");}
 }
}
