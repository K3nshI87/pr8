package ru.mirea;
import java.util.*;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.core.MessagePostProcessor;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import ru.mirea.contracts.Models.OrderCreated;
class OutboxTest {
 private void run(boolean ack) throws Exception {
  var db=mock(JdbcTemplate.class);var rabbit=mock(RabbitTemplate.class);var json=new ObjectMapper();var event=new OrderCreated(UUID.randomUUID(),UUID.randomUUID(),"Sergey","Moscow",new BigDecimal("170"),"trace-unit");
  when(db.queryForList(anyString())).thenReturn(List.of(Map.of("event_id",event.eventId(),"payload",json.writeValueAsString(event),"request_id",event.requestId())));
  doAnswer(inv->{CorrelationData cd=inv.getArgument(4);cd.getFuture().complete(new CorrelationData.Confirm(ack,null));return null;}).when(rabbit).convertAndSend(anyString(),anyString(),any(Object.class),any(MessagePostProcessor.class),any(CorrelationData.class));
  new Outbox(db,rabbit,json).publish();
  verify(db).update("UPDATE outbox SET attempts=attempts+1 WHERE event_id=?",event.eventId());
  if(ack)verify(db).update("UPDATE outbox SET sent=TRUE WHERE event_id=?",event.eventId());
  else verify(db,never()).update(eq("UPDATE outbox SET sent=TRUE WHERE event_id=?"),any(UUID.class));
 }
 @Test void marksSentOnlyAfterBrokerAck() throws Exception{run(true);}
 @Test void retainsPendingOnBrokerNack() throws Exception{run(false);}
}
