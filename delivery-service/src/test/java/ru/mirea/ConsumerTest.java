package ru.mirea;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import ru.mirea.contracts.Models.OrderCreated;
import static org.junit.jupiter.api.Assertions.*;
class ConsumerTest {
 JdbcTemplate db;Consumer consumer;OrderCreated event;
 @BeforeEach void setup(){
  var data=new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=PostgreSQL;DB_CLOSE_DELAY=-1","sa","");db=new JdbcTemplate(data);
  db.execute("CREATE TABLE processed_events(event_id UUID PRIMARY KEY,order_id UUID)");
  db.execute("CREATE TABLE deliveries(order_id UUID PRIMARY KEY,origin_event_id UUID UNIQUE,customer VARCHAR,address VARCHAR,price NUMERIC,status VARCHAR,request_id VARCHAR)");
  db.execute("CREATE TABLE delivery_events(order_id UUID,status VARCHAR,request_id VARCHAR,instance_id VARCHAR)");
  auditTable();consumer=new Consumer(db,new TransactionTemplate(new DataSourceTransactionManager(data)),"test-instance");
  event=new OrderCreated(UUID.randomUUID(),UUID.randomUUID(),"Sergey","Moscow",new BigDecimal("170"),"trace-test");
 }
 void auditTable(){db.execute("CREATE TABLE consumer_audit(event_id UUID,order_id UUID,request_id VARCHAR,outcome VARCHAR,instance_id VARCHAR)");}
 long count(String table){return db.queryForObject("SELECT COUNT(*) FROM "+table,Long.class);}
 @Test void duplicateEventAndDuplicateOrderCreateExactlyOneDelivery(){consumer.receive(event);consumer.receive(event);consumer.receive(new OrderCreated(UUID.randomUUID(),event.orderId(),event.customer(),event.address(),event.price(),event.requestId()));assertEquals(1,count("deliveries"));assertEquals(1,count("delivery_events"));assertEquals(3,count("consumer_audit"));assertEquals(2,db.queryForObject("SELECT COUNT(*) FROM consumer_audit WHERE outcome='DUPLICATE_IGNORED'",Long.class));}
 @Test void databaseFailureRollsBackClaimAndDelivery(){db.execute("DROP TABLE consumer_audit");assertThrows(RuntimeException.class,()->consumer.receive(event));assertEquals(0,count("processed_events"));assertEquals(0,count("deliveries"));assertEquals(0,count("delivery_events"));auditTable();consumer.receive(event);assertEquals(1,count("deliveries"));}
 @Test void terminalStatesAndSkippedTransitionsAreRejected(){assertTrue(Deliveries.allowed(Deliveries.Status.CREATED,Deliveries.Status.ACCEPTED));assertTrue(Deliveries.allowed(Deliveries.Status.IN_TRANSIT,Deliveries.Status.DELIVERED));assertFalse(Deliveries.allowed(Deliveries.Status.CREATED,Deliveries.Status.DELIVERED));assertFalse(Deliveries.allowed(Deliveries.Status.IN_TRANSIT,Deliveries.Status.CANCELLED));for(var state:Deliveries.Status.values()){assertFalse(Deliveries.allowed(Deliveries.Status.DELIVERED,state));assertFalse(Deliveries.allowed(Deliveries.Status.CANCELLED,state));}}
}
