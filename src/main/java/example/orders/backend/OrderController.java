package example.orders.backend;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
@RestController
@RequestMapping("/api/v1")
public class OrderController {
    private final OrderService service;
    public OrderController(OrderService service){this.service=service;}
    public record CreateOrder(@NotBlank @Pattern(regexp="[A-Z0-9-]{1,30}") String sku,@Min(1) @Max(100) int quantity) {}
    @PostMapping(value="/orders",consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<OrderService.Receipt> submit(@RequestHeader("Idempotency-Key") String key,@Valid @RequestBody CreateOrder order){var r=service.submit(key,order.sku(),order.quantity());return ResponseEntity.status(r.replayed()?200:202).body(r);}
    @GetMapping("/orders/{id}") public Map<String,Object> detail(@PathVariable UUID id){return service.detail(id);}
    @GetMapping("/orders/{id}/events") public List<Map<String,Object>> events(@PathVariable UUID id){return service.events(id);}
    @GetMapping("/snapshot") public Map<String,Object> snapshot(){return service.snapshot();}
    @ExceptionHandler(IllegalArgumentException.class) public ResponseEntity<Map<String,String>> invalid(){return ResponseEntity.badRequest().body(Map.of("error","Invalid request"));}
}
