# Rate limiter: token bucket + Redis Lua

A small Spring Boot example: each `clientId` gets a bucket with **5 tokens**, refilled continuously at **1 token/second**. A request consumes one token; an empty bucket returns HTTP **429**. Buckets are shared across app instances using the same Redis.

## Run

Requires Java 17+, Maven, and Redis running locally (or set `REDIS_HOST`, `REDIS_PORT`, and `REDIS_PASSWORD`). No database is needed.

```bash
redis-cli ping                 # PONG
mvn spring-boot:run
```

In another terminal, use a fresh client ID:

```bash
for n in {1..6}; do curl -s -o /dev/null -w '%{http_code}\n' 'http://localhost:8080/hello?clientId=alice'; done
sleep 1
curl -i 'http://localhost:8080/hello?clientId=alice'
redis-cli HGETALL rate-limit:alice
```

Six rapid requests normally return five `200`s and one `429`; after a second, another token is available. Timing and previous requests affect results. A different `clientId` has its own bucket.

For an LLD interview, [JavaRateLimiter.java](src/main/java/learning/ratelimiter/JavaRateLimiter.java) implements the same algorithm in Java. In [DemoController.java](src/main/java/learning/ratelimiter/DemoController.java), comment the Redis `allowed` line and uncomment the Java line to switch; Redis is not needed for Java mode. The two implementations keep separate buckets, so switching starts with a fresh Java bucket. Java buckets live in one app process, reset on restart, and are not removed when idle; Redis buckets are shared across instances and expire.

## Interview explanation

- [RateLimiter.java](src/main/java/learning/ratelimiter/RateLimiter.java) calls [token-bucket.lua](src/main/resources/lua/token-bucket.lua) with one Redis key, capacity, and refill rate.
- Lua gets Redis server time, refills based on elapsed time (including fractional tokens), caps at capacity, and consumes one token if available. The read, decision, write, and expiry run atomically, so concurrent requests cannot spend the same token.
- The Java version uses a concurrent map and synchronizes each bucket's refill and consumption, allowing different clients to proceed independently within one process.
- The key expires after enough idle time to refill an empty bucket. A new bucket starts full. Redis being unavailable causes the request to fail; there is no local fallback.
- `clientId` is caller-supplied for this demo; a real service should use a trusted authenticated identity. This is a token bucket, unlike the fixed-window counter in the Redis study project.
