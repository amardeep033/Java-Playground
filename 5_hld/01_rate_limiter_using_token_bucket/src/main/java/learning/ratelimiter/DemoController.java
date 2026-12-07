package learning.ratelimiter;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class DemoController {
    private final RateLimiter limiter;
    private final JavaRateLimiter javaLimiter;

    public DemoController(RateLimiter limiter, JavaRateLimiter javaLimiter) {
        this.limiter = limiter;
        this.javaLimiter = javaLimiter;
    }

    @GetMapping("/hello")
    public ResponseEntity<String> hello(@RequestParam String clientId) {
        if (clientId.isBlank()) 
            return ResponseEntity.badRequest().body("clientId is required");
        
        boolean allowed = limiter.allow(clientId); // Redis + Lua
        // boolean allowed = javaLimiter.allow(clientId); // In-memory Java; comment the line above to switch
        
        if (!allowed)
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body("Rate limit exceeded");
        return ResponseEntity.ok("Hello, " + clientId);
    }
}
