package learning.circuitbreaker;

import java.util.List;
import java.util.function.Supplier;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

@Service
public class RedisCircuitBreaker {
    private static final List<String> KEY = List.of("circuit-breaker:demo");

    // to check -- currently do i have permission + open -> half open
    private static final RedisScript<Long> ACQUIRE = RedisScript.of(new ClassPathResource("lua/acquire.lua"), Long.class);
    // to change state: closed -> open + half open -> closed
    private static final RedisScript<Long> COMPLETE = RedisScript.of(new ClassPathResource("lua/complete.lua"), Long.class);

    private final StringRedisTemplate redis;

    public RedisCircuitBreaker(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public <T> T execute(Supplier<T> operation) {

        // 0: stuck + someone else processing trial + open < 10sec
        // gen+1: open > 10 sec[open -> half open] + closed
        Long permission = redis.execute(ACQUIRE, KEY);

        // can't process(generation=0)
        if (permission == null || permission == 0) 
            throw new IllegalStateException("Circuit is open");

        // can process
        String generation = Long.toString(permission - 1);
        T result;

        try {
            // process
            result = operation.get(); 
        } catch (RuntimeException e) {
            // script, key, arg1, arg2
            // closed -> open
            redis.execute(COMPLETE, KEY, generation, "failure");
            throw e;
        }

        // half open -> closed or remain in closed
        redis.execute(COMPLETE, KEY, generation, "success");
        return result;
    }
}

// Think of generation as a version number for the circuit. 
// Each permitted request remembers the version at which it started. 
// When it finishes, its result is accepted only if that version is still current.
// It prevents old requests from modifying the current circuit breaker state.
// starts at closed 0 and any change in circuit , increment it by 1