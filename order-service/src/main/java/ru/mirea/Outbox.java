package ru.mirea;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.slf4j.*;
import ru.mirea.contracts.Models.OrderCreated;
@Component public class Outbox {
 private final JdbcTemplate db;private final RabbitTemplate rabbit;private final ObjectMapper json;
 public Outbox(JdbcTemplate db,RabbitTemplate rabbit,ObjectMapper json){this.db=db;this.rabbit=rabbit;this.json=json;}
 @Scheduled(fixedDelayString="${app.outbox-interval:700}") public void publish(){
  for(var row:db.queryForList("SELECT * FROM outbox WHERE sent=FALSE ORDER BY created_at LIMIT 10")){
   String eventId=row.get("event_id").toString();MDC.put("requestId",row.get("request_id").toString());
   try{
    var event=json.readValue(row.get("payload").toString(),OrderCreated.class);var correlation=new CorrelationData(java.util.UUID.randomUUID().toString());
    db.update("UPDATE outbox SET attempts=attempts+1 WHERE event_id=?",event.eventId());
    rabbit.convertAndSend(Broker.EXCHANGE,Broker.KEY,event,message->{message.getMessageProperties().setMessageId(eventId);message.getMessageProperties().setHeader("X-Request-ID",event.requestId());message.getMessageProperties().setDeliveryMode(org.springframework.amqp.core.MessageDeliveryMode.PERSISTENT);return message;},correlation);
    var confirm=correlation.getFuture().get(2,TimeUnit.SECONDS);
    if(!confirm.isAck() || correlation.getReturned()!=null)throw new IllegalStateException("Broker did not route and confirm event");
    db.update("UPDATE outbox SET sent=TRUE WHERE event_id=?",event.eventId());
    LoggerFactory.getLogger(Outbox.class).info("BROKER_CONFIRMED event={} order={} exchange={}",eventId,event.orderId(),Broker.EXCHANGE);
   }catch(Exception e){LoggerFactory.getLogger(Outbox.class).warn("OUTBOX_RETRY event={} reason={}",eventId,e.getClass().getSimpleName());}
   finally{MDC.remove("requestId");}
  }
 }
}
