package ru.mirea;
import java.io.IOException;
import java.util.UUID;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.slf4j.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
@Component public class TraceFilter extends OncePerRequestFilter {
 public static String valid(String value) {return value!=null && value.matches("[A-Za-z0-9._-]{1,80}")?value:UUID.randomUUID().toString();}
 protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain) throws ServletException,IOException {
   String id=valid(request.getHeader("X-Request-ID"));MDC.put("requestId",id);response.setHeader("X-Request-ID",id);
   try {chain.doFilter(request,response);} finally {if(request.getRequestURI().startsWith("/api/"))LoggerFactory.getLogger(TraceFilter.class).info("{} {} status={}",request.getMethod(),request.getRequestURI(),response.getStatus());MDC.remove("requestId");}
 }
}
