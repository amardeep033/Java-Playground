-- checking : closed -> allow
-- checking : open -> if 10 sec pass make it half open and allow one else dont allow
-- HALF_OPEN can be present during another request’s acquire because the trial call runs outside Redis and may take time to finish.

local time = redis.call('TIME')
local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)

local data = redis.call('HMGET', KEYS[1], 'state', 'generation', 'openedAt', 'trialAt')
local state = data[1] or 'CLOSED'
local generation = tonumber(data[2]) or 0

-- special case: if stuck in half open + more than 30 sec --> then make it open
if state == 'HALF_OPEN' and now - tonumber(data[4]) >= 30000 then
    generation = generation + 1
    state = 'OPEN'
    redis.call('HSET', KEYS[1], 'state', state, 'generation', generation, 'openedAt', now)
    return 0
end

-- if in OPEN, check > 10 sec, then go to half state and allow else reject 
if state == 'OPEN' then
    if now - tonumber(data[3]) < 10000 
        then return 0 
    end
    redis.call('HSET', KEYS[1], 'state', 'HALF_OPEN', 'trialAt', now)
    return generation + 1
end

-- if in half open --> some other trial request is processing
if state == 'HALF_OPEN' 
    then return 0 
end

-- closed state
return generation + 1


-- return 0: stuck + someone else processing trial + open < 10sec
-- return gen+1: open > 10 sec + closed