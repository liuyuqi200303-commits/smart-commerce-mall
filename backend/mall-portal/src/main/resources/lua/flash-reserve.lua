-- Keys: stock hash, member claims, payloads, pending deliveries.
-- Args: relation ID, member key, request ID, payload, session end (ms).
local time = redis.call('TIME')
local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
if now >= tonumber(ARGV[5]) then return 'CLOSED' end

local previous = redis.call('HGET', KEYS[2], ARGV[2])
if previous then
    if string.sub(previous, 1, 2) == 'C:' then
        return string.sub(previous, 3)
    end
    return previous
end
local remaining = redis.call('HGET', KEYS[1], ARGV[1])
if not remaining then return 'NOT_READY' end
if tonumber(remaining) <= 0 then return 'SOLD_OUT' end

redis.call('HINCRBY', KEYS[1], ARGV[1], -1)
redis.call('HSET', KEYS[2], ARGV[2], ARGV[3])
redis.call('HSET', KEYS[3], ARGV[3], ARGV[4])
redis.call('ZADD', KEYS[4], now, ARGV[3])
return ARGV[3]
