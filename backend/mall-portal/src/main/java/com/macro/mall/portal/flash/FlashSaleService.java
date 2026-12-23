package com.macro.mall.portal.flash;

import com.macro.mall.common.exception.Asserts;
import com.macro.mall.portal.flash.FlashSaleRecords.Campaign;
import com.macro.mall.portal.flash.FlashSaleRecords.Request;
import com.macro.mall.portal.flash.FlashSaleRecords.Result;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FlashSaleService {
    private final FlashReservationStore reservationStore;
    private final FlashSaleRepository repository;

    public String reserve(long relationId, long memberId, long skuId, long addressId) {
        Campaign campaign = reservationStore.campaign(relationId);
        if (campaign == null) {
            campaign = repository.activeCampaign(relationId);
            if (campaign == null) {
                Asserts.fail("该秒杀商品当前不可购买");
            }
            reservationStore.cacheCampaign(relationId, campaign);
        }
        if (!reservationStore.stockInitialized(relationId)) {
            reservationStore.initializeStock(relationId, repository.initializeStock(relationId, campaign.quantity()));
        }
        Request request = new Request(UUID.randomUUID().toString(), relationId, memberId, skuId,
                addressId, campaign.productId(), campaign.price(), System.currentTimeMillis());
        String result = reservationStore.reserve(request, campaign.endAt());
        if ("CLOSED".equals(result)) Asserts.fail("场次已结束");
        if ("SOLD_OUT".equals(result)) Asserts.fail("活动库存已售罄");
        if (result == null || "NOT_READY".equals(result)) Asserts.fail("活动库存暂不可用");
        return result;
    }

    public OrderStatus status(UUID requestId, long memberId) {
        String id = requestId.toString();
        Result result = repository.find(id, memberId);
        if (result != null) return new OrderStatus(result.state(), result.orderId(), result.reason());
        Request pending = reservationStore.find(id);
        if (pending != null && pending.memberId() == memberId) {
            return new OrderStatus("PENDING", null, null);
        }
        // The consumer may have committed and removed the Redis payload since the first read.
        result = repository.find(id, memberId);
        if (result == null) Asserts.fail("抢购记录不存在");
        return new OrderStatus(result.state(), result.orderId(), result.reason());
    }

    public record OrderStatus(String status, Long orderId, String reason) {
    }
}
