package com.macro.mall.portal.flash;

import java.math.BigDecimal;

public final class FlashSaleRecords {
    private FlashSaleRecords() {
    }

    public record Campaign(long productId, int quantity, BigDecimal price, long endAt) {
    }

    public record Request(String id, long relationId, long memberId, long skuId, long addressId,
                          long productId, BigDecimal price, long acceptedAt) {
    }

    public record Result(String requestId, long relationId, long memberId, Long orderId, String state, String reason) {
    }
}
