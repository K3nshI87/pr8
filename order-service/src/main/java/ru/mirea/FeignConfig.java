package ru.mirea;
import feign.RequestInterceptor;
import org.springframework.context.annotation.*;
import org.springframework.web.context.request.*;
import org.slf4j.MDC;
@Configuration public class FeignConfig {
 @Bean RequestInterceptor correlation(){return template->{
   String id=MDC.get("requestId");if(id!=null)template.header("X-Request-ID",id);
   if(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes a){String bearer=a.getRequest().getHeader("Authorization");if(bearer!=null)template.header("Authorization",bearer);}
 };}
}
