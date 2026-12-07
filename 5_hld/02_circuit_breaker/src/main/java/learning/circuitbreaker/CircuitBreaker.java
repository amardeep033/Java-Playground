package learning.circuitbreaker;

import java.util.function.Supplier;
import org.springframework.stereotype.Service;

@Service
public class CircuitBreaker {
    private static final int FAILURE_THRESHOLD = 3;
    private static final long WAIT_NANOS = 10_000_000_000L; // 10 seconds
    private enum State { CLOSED, OPEN, HALF_OPEN }

    private State state = State.CLOSED;
    private int failures;
    private long openedAt;
    private long generation;

    public <T> T execute(Supplier<T> operation) {
        long attempt = acquirePermission();
        try {
            T result = operation.get();
            onSuccess(attempt);
            return result;
        } catch (RuntimeException e) {
            onFailure(attempt);
            throw e;
        }
    }

    // if in OPEN, check > 10 sec, then go to half state and allow else reject 
    private synchronized long acquirePermission() {
        if (state == State.OPEN && System.nanoTime() - openedAt >= WAIT_NANOS) {
            state = State.HALF_OPEN; // Permit one trial request.
            return generation;
        }
        if (state != State.CLOSED) 
            throw new IllegalStateException("Circuit is open");
        return generation;
    }

    // "success": half open to closed + remain in closed
    private synchronized void onSuccess(long attempt) {
        if (attempt != generation) 
            return; // Ignore older in-flight requests.
        failures = 0;
        if (state == State.HALF_OPEN) {
            state = State.CLOSED;
            generation++;
        }
    }

    // "failure": closed to open + half open to open
    private synchronized void onFailure(long attempt) {
        if (attempt != generation) 
            return;
        if (state == State.HALF_OPEN || ++failures >= FAILURE_THRESHOLD) {
            state = State.OPEN;
            openedAt = System.nanoTime();
            generation++;
        }
    }
}
