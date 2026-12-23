-- Args: relation ID, member key, request ID, terminal state.
local claim = redis.call('HGET', KEYS[2], ARGV[2])
if claim == ARGV[3] and (ARGV[4] == 'REJECTED' or ARGV[4] == 'CANCELLED') then
    if redis.call('HEXISTS', KEYS[1], ARGV[1]) == 1 then
        redis.call('HINCRBY', KEYS[1], ARGV[1], 1)
    end
    if ARGV[4] == 'CANCELLED' then
        -- An order was already created for this member. Keep the one-order restriction.
        redis.call('HSET', KEYS[2], ARGV[2], 'C:' .. ARGV[3])
    else
        redis.call('HDEL', KEYS[2], ARGV[2])
    end
end
redis.call('HDEL', KEYS[3], ARGV[3])
redis.call('ZREM', KEYS[4], ARGV[3])
return 1
