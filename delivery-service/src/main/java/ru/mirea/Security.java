package ru.mirea;
import org.springframework.context.annotation.*;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
@Configuration public class Security {
 @Bean SecurityWebFilterChain webChain(ServerHttpSecurity h){return h.csrf(c->c.disable())
   .authorizeExchange(a->a.pathMatchers("/","/index.html","/auth/**","/actuator/health/**").permitAll().pathMatchers(org.springframework.http.HttpMethod.POST,"/api/orders/*/replay").hasAuthority("SCOPE_operations").pathMatchers(org.springframework.http.HttpMethod.POST,"/api/orders").hasAuthority("SCOPE_orders.write").pathMatchers(org.springframework.http.HttpMethod.PUT,"/api/deliveries/**").hasAuthority("SCOPE_orders.write").anyExchange().hasAuthority("SCOPE_api"))
   .oauth2ResourceServer(o->o.jwt(Customizer.withDefaults())).build();}
}
