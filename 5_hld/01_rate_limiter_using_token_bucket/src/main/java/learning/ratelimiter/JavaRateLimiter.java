package learning.ratelimiter;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Service;

@Service
public class JavaRateLimiter {
    private static final double CAPACITY = 5;
    private static final double REFILL_PER_SECOND = 1;
    private final ConcurrentMap<String, Bucket> buckets = new ConcurrentHashMap<>();

    public boolean allow(String clientId) {
        return buckets.computeIfAbsent(clientId, ignored -> new Bucket()).allow();
    }

    private static class Bucket {
        private double tokens = CAPACITY;
        private long updated = System.nanoTime();

        // Keep refill and consumption together for concurrent requests to the same bucket.
        synchronized boolean allow() {
            long now = System.nanoTime();
            double elapsedSeconds = (now - updated) / 1_000_000_000.0;

            tokens = Math.min(CAPACITY, tokens + elapsedSeconds * REFILL_PER_SECOND);
            updated = now;

            if (tokens < 1) 
                return false;
            
            tokens--;
            return true;
        }
    }
}
