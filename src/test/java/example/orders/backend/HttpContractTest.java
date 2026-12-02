package example.orders.backend;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import java.net.URI;
import java.net.http.*;
import static org.junit.jupiter.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties="orders.worker-enabled=false")
class HttpContractTest {
 @LocalServerPort int port;
 HttpResponse<String> send(String body,String key)throws Exception{var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+"/api/v1/orders")).header("Content-Type","application/json");if(key!=null)b.header("Idempotency-Key",key);return HttpClient.newHttpClient().send(b.POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());}
 @Test void contracts()throws Exception{String key="http-"+java.util.UUID.randomUUID();assertEquals(202,send("{\"sku\":\"MAT-01\",\"quantity\":1}",key).statusCode());assertEquals(200,send("{\"sku\":\"MAT-01\",\"quantity\":1}",key).statusCode());assertEquals(409,send("{\"sku\":\"MAT-01\",\"quantity\":2}",key).statusCode());assertEquals(400,send("{\"sku\":\"MAT-01\",\"quantity\":0}",key).statusCode());assertEquals(400,send("{\"sku\":\"MAT-01\",\"quantity\":1}",null).statusCode());}
}
