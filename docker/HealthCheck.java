import java.net.URI;
import java.net.http.*;
import java.time.Duration;
public class HealthCheck{public static void main(String[]args){try{var client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();var r=client.send(HttpRequest.newBuilder(URI.create(System.getenv("HEALTHCHECK_URL"))).timeout(Duration.ofSeconds(4)).GET().build(),HttpResponse.BodyHandlers.discarding());System.exit(r.statusCode()==200?0:1);}catch(Exception e){System.exit(1);}}}
