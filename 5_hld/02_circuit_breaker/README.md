# Circuit breaker: Java

A small Spring Boot example of a circuit breaker around a simulated downstream call. It opens after **3 consecutive failures** and waits **10 seconds** before allowing one trial request.

## Run

Requires Java 17+, Maven, and Redis running locally for the default Redis + Lua mode.

```bash
mvn spring-boot:run
```

In another terminal:

```bash
curl -i 'http://localhost:8080/hello'             # 200: service succeeds
for n in {1..3}; do curl -i 'http://localhost:8080/hello?fail=true'; done  # 503: service fails
curl -i 'http://localhost:8080/hello'             # 503: circuit is open; no service call
sleep 10
curl -i 'http://localhost:8080/hello'             # 200: trial succeeds, circuit closes
```

After the wait, `?fail=true` makes the trial fail and opens the circuit for another 10 seconds.

## Interview explanation

- [CircuitBreaker.java](src/main/java/learning/circuitbreaker/CircuitBreaker.java) implements **CLOSED** (calls pass through), **OPEN** (calls rejected), and **HALF_OPEN** (one trial call).
- A successful call resets consecutive failures. A failed trial reopens the circuit; a successful trial closes it. State changes are synchronized, and old in-flight results cannot change a newer state.
- [DemoController.java](src/main/java/learning/circuitbreaker/DemoController.java) simulates the downstream service using `fail=true` and returns 503 on failure or rejection.
- State lives in one app process and resets on restart. This example counts runtime exceptions as failures; configure real systems for their own failure and timeout policies.

## Redis + Lua option

Redis + Lua is the default. In [DemoController.java](src/main/java/learning/circuitbreaker/DemoController.java), comment the Redis call and uncomment the Java call to switch to in-memory mode. Start Redis first (`redis-cli ping`); configure `REDIS_HOST`, `REDIS_PORT`, and `REDIS_PASSWORD` if needed. The two implementations keep independent state. Reset the Redis example with `redis-cli DEL circuit-breaker:demo`.

[RedisCircuitBreaker.java](src/main/java/learning/circuitbreaker/RedisCircuitBreaker.java) uses [acquire.lua](src/main/resources/lua/acquire.lua) to atomically permit a call, then [complete.lua](src/main/resources/lua/complete.lua) to record its result. The downstream call happens in Java between the scripts. Redis shares state across app instances; the scripts prevent concurrent trial calls and ignore results from older generations. A trial abandoned for 30 seconds is reopened on the next request, followed by the normal 10-second wait. Set a downstream timeout shorter than that trial lease. Redis failures cause the request to fail.
