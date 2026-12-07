-- KEYS[1]: client bucket; ARGV: capacity, tokens per second.
local capacity = tonumber(ARGV[1])
local rate = tonumber(ARGV[2])

-- Converts time into seconds with decimal precision, e.g. ["1796477640", "250000"] to 1796477640.250.
local time = redis.call('TIME')
local now = tonumber(time[1]) + tonumber(time[2]) / 1000000 

-- Reads available tokens and last updated timestamp from the Redis hash and if not available, start fresh
local bucket = redis.call('HMGET', KEYS[1], 'tokens', 'updated')
local tokens = tonumber(bucket[1]) or capacity
local updated = tonumber(bucket[2]) or now

-- Clamp a backward clock adjustment so it cannot create extra tokens later.
now = math.max(now, updated)
tokens = math.min(capacity, tokens + (now - updated) * rate)

local allowed = 0
if tokens >= 1 then
    tokens = tokens - 1
    allowed = 1
end

-- Saves remaining tokens and current timestamp back to Redis.
redis.call('HSET', KEYS[1], 'tokens', tokens, 'updated', now)
-- An idle bucket can be discarded once it would be full again.
redis.call('EXPIRE', KEYS[1], math.ceil(capacity / rate))

return allowed
