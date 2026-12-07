package learning.ratelimiter;

import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

@Service
public class RateLimiter {
    private static final RedisScript<Long> SCRIPT = RedisScript.of(new ClassPathResource("lua/token-bucket.lua"), Long.class);
    private final StringRedisTemplate redis;

    public RateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public boolean allow(String clientId) {
        // Capacity: 5 tokens --- refill: 1 token per second
        // so 5 request in one second and then 1 request per second is allowed if continuous request is made 
        // otherwise bucket fills up again and cycle repeats
        return Long.valueOf(1).equals(redis.execute(SCRIPT,List.of("rate-limit:" + clientId), "5", "1"));
    }
}
