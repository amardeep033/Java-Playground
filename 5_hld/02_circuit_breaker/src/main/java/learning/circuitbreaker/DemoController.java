package learning.circuitbreaker;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DemoController {
    private final CircuitBreaker circuitBreaker;
    private final RedisCircuitBreaker redisCircuitBreaker;

    public DemoController(CircuitBreaker circuitBreaker, RedisCircuitBreaker redisCircuitBreaker) {
        this.circuitBreaker = circuitBreaker;
        this.redisCircuitBreaker = redisCircuitBreaker;
    }

    @GetMapping("/hello")
    public ResponseEntity<String> hello(@RequestParam(defaultValue = "false") boolean fail) {
        try {
            
            // lambda expression passing callService fn as argument to execute fn
            // String result = circuitBreaker.execute(() -> callService(fail)); // In-memory Java
            String result = redisCircuitBreaker.execute(() -> callService(fail)); // Redis + Lua

            return ResponseEntity.ok(result);
        } catch (RuntimeException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(e.getMessage());
        }
    }

    // Simulates a downstream service; replace this with a real service call.
    private String callService(boolean fail) {
        if (fail) 
            throw new RuntimeException("Downstream service failed");
        return "Hello from downstream service";
    }
}


// closed -- all pass
// 3 fail -- open 
// 10 sec -- half open -- only one pass
