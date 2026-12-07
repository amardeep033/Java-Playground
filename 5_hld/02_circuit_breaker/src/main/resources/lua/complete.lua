-- "success": half open to closed
-- "failure": closed to open

-- cmd, key, fld1, fldn
local data = redis.call('HMGET', KEYS[1], 'state', 'generation', 'failures', 'trialAt')
local state = data[1] or 'CLOSED'
local generation = tonumber(data[2]) or 0

-- if generation passed doesnt match with generation in redis, means someone overwritten
if tonumber(ARGV[1]) ~= generation 
    then return 0 
end

-- checks whether the HALF_OPEN trial took too long, regardless of whether its result was "success" or "failure"
if state == 'HALF_OPEN' then
    local time = redis.call('TIME')
    local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
    if now - tonumber(data[4]) >= 30000 then
        redis.call('HSET', KEYS[1], 'state', 'OPEN', 'openedAt', now, 'generation', generation + 1)
        return 0
    end
end

-- "success": half open to closed + remain in closed
if ARGV[2] == 'success' then
    if state == 'HALF_OPEN' then
        redis.call('HSET', KEYS[1], 'state', 'CLOSED', 'failures', 0, 'generation', generation + 1)
    else
        redis.call('HSET', KEYS[1], 'failures', 0)
    end
-- "failure": closed to open + half open to open
else
    local failures = (tonumber(data[3]) or 0) + 1
    if state == 'HALF_OPEN' or failures >= 3 then
        local time = redis.call('TIME')
        local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
        redis.call('HSET', KEYS[1], 'state', 'OPEN', 'failures', failures, 'openedAt', now, 'generation', generation + 1)
    else
        redis.call('HSET', KEYS[1], 'failures', failures)
    end
end

return 1
