-- Lease a bounded batch before publishing. A missing ACK leaves it eligible for retry.
local time = redis.call('TIME')
local now = tonumber(time[1]) * 1000 + math.floor(tonumber(time[2]) / 1000)
local batch = redis.call('ZRANGEBYSCORE', KEYS[1], '-inf', now, 'LIMIT', 0, ARGV[1])
for _, id in ipairs(batch) do
    redis.call('ZADD', KEYS[1], now + tonumber(ARGV[2]), id)
end
return batch
