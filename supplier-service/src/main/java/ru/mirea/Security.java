package ru.mirea;
import org.springframework.context.annotation.*;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
@Configuration public class Security {
 @Bean SecurityFilterChain chain(HttpSecurity h) throws Exception {return h.csrf(c->c.disable())
   .authorizeHttpRequests(a->a.requestMatchers("/actuator/health/**").permitAll().requestMatchers(org.springframework.http.HttpMethod.POST,"/api/orders/*/replay").hasAuthority("SCOPE_operations").requestMatchers(org.springframework.http.HttpMethod.POST,"/api/orders").hasAuthority("SCOPE_orders.write").anyRequest().hasAuthority("SCOPE_api"))
   .oauth2ResourceServer(o->o.jwt(Customizer.withDefaults())).build();}
}
