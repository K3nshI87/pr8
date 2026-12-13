package ru.mirea;
import java.security.*;
import java.security.interfaces.*;
import java.util.UUID;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.source.*;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.server.authorization.client.*;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
@Configuration public class Auth {
 @Bean @Order(1) SecurityFilterChain authorization(HttpSecurity http) throws Exception {
    OAuth2AuthorizationServerConfiguration.applyDefaultSecurity(http);return http.build();
 }
 @Bean @Order(2) SecurityFilterChain others(HttpSecurity http) throws Exception {
    return http.csrf(c->c.disable()).authorizeHttpRequests(a->a.anyRequest().permitAll()).build();
 }
 @Bean RegisteredClientRepository clients(@Value("${app.client-secret}") String secret) {
    return new InMemoryRegisteredClientRepository(RegisteredClient.withId(UUID.randomUUID().toString())
      .clientId("pr8-demo").clientSecret("{noop}"+secret)
      .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
      .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
      .scope("api").scope("orders.write").scope("operations").tokenSettings(org.springframework.security.oauth2.server.authorization.settings.TokenSettings.builder().accessTokenTimeToLive(java.time.Duration.ofMinutes(30)).build()).build());
 }
 @Bean JWKSource<SecurityContext> keys() throws Exception {
    var generator=KeyPairGenerator.getInstance("RSA");generator.initialize(2048);var pair=generator.generateKeyPair();
    var key=new com.nimbusds.jose.jwk.RSAKey.Builder((RSAPublicKey)pair.getPublic()).privateKey((RSAPrivateKey)pair.getPrivate()).keyID(UUID.randomUUID().toString()).build();
    return new ImmutableJWKSet<>(new JWKSet(key));
 }
 @Bean AuthorizationServerSettings settings(@Value("${app.issuer}") String issuer) {return AuthorizationServerSettings.builder().issuer(issuer).build();}
}
