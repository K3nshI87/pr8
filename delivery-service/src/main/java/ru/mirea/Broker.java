package ru.mirea;
import org.springframework.context.annotation.*;
import org.springframework.amqp.core.*;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
@Configuration public class Broker {
 public static final String EXCHANGE="orders.events",QUEUE="delivery.orders",KEY="order.created";
 @Bean DirectExchange exchange(){return new DirectExchange(EXCHANGE,true,false);}
 @Bean DirectExchange deadExchange(){return new DirectExchange("delivery.dlx",true,false);}
 @Bean Queue queue(){return QueueBuilder.durable(QUEUE).deadLetterExchange("delivery.dlx").deadLetterRoutingKey("orders.dead").build();}
 @Bean Queue deadQueue(){return QueueBuilder.durable("delivery.orders.dlq").build();}
 @Bean Binding binding(){return BindingBuilder.bind(queue()).to(exchange()).with(KEY);}
 @Bean Binding deadBinding(){return BindingBuilder.bind(deadQueue()).to(deadExchange()).with("orders.dead");}
 @Bean Jackson2JsonMessageConverter jsonConverter(){return new Jackson2JsonMessageConverter();}
}
