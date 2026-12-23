package com.macro.mall.portal.flash;

import com.macro.mall.portal.flash.FlashSaleRecords.Campaign;
import com.macro.mall.portal.flash.FlashSaleRecords.Request;
import com.macro.mall.portal.flash.FlashSaleRecords.Result;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class FlashReservationStore {
    // One hash tag keeps all script keys in the same Redis Cluster slot.
    private static final String PREFIX = "mall:{flash-sale}:";
    private static final String STOCK = PREFIX + "stock";
    private static final String PAYLOADS = PREFIX + "payloads";
    private static final String DELIVERIES = PREFIX + "deliveries";
    private static final List<String> KEYS = List.of(STOCK, PREFIX + "claims", PAYLOADS, DELIVERIES);
    private static final RedisScript<String> RESERVE =
            RedisScript.of(new ClassPathResource("lua/flash-reserve.lua"), String.class);
    private static final RedisScript<List> DUE =
            RedisScript.of(new ClassPathResource("lua/flash-due.lua"), List.class);
    private static final RedisScript<Long> SETTLE =
            RedisScript.of(new ClassPathResource("lua/flash-settle.lua"), Long.class);
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    Campaign campaign(long relationId) {
        return decode(redis.opsForValue().get(PREFIX + "campaign:" + relationId), Campaign.class);
    }

    void cacheCampaign(long relationId, Campaign campaign) {
        redis.opsForValue().set(PREFIX + "campaign:" + relationId, encode(campaign), Duration.ofSeconds(5));
    }

    void initializeStock(long relationId, int quantity) {
        redis.opsForHash().putIfAbsent(STOCK, Long.toString(relationId), Integer.toString(quantity));
    }

    boolean stockInitialized(long relationId) {
        return redis.opsForHash().hasKey(STOCK, Long.toString(relationId));
    }

    String reserve(Request request, long endAt) {
        return redis.execute(RESERVE, KEYS, Long.toString(request.relationId()),
                memberKey(request.relationId(), request.memberId()), request.id(),
                encode(request), Long.toString(endAt));
    }

    Request find(String requestId) {
        return decode((String) redis.opsForHash().get(PAYLOADS, requestId), Request.class);
    }

    List<String> due() {
        List<?> ids = redis.execute(DUE, List.of(DELIVERIES), "50", "30000");
        return ids == null ? List.of() : ids.stream().map(String.class::cast).toList();
    }

    void settle(Result result) {
        redis.execute(SETTLE, KEYS, Long.toString(result.relationId()),
                memberKey(result.relationId(), result.memberId()), result.requestId(), result.state());
    }

    private static String memberKey(long relationId, long memberId) {
        return relationId + ":" + memberId;
    }

    private String encode(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to encode flash sale state", exception);
        }
    }

    private <T> T decode(String value, Class<T> type) {
        if (value == null) return null;
        try {
            return json.readValue(value, type);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to decode flash sale state", exception);
        }
    }
}
