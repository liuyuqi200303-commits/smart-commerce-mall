package com.macro.mall.portal.shopping;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.macro.mall.mapper.PmsProductMapper;
import com.macro.mall.mapper.PmsSkuStockMapper;
import com.macro.mall.model.*;
import com.macro.mall.portal.domain.CartPromotionItem;
import com.macro.mall.portal.domain.SmsCouponHistoryDetail;
import com.macro.mall.portal.service.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ShoppingCheckoutTest {
    private final OmsCartItemService cart = mock(OmsCartItemService.class);
    private final CartPromotionItem line = new CartPromotionItem();
    private final CartProposalService service;

    @SuppressWarnings("unchecked")
    ShoppingCheckoutTest() {
        var skus = mock(PmsSkuStockMapper.class);
        var products = mock(PmsProductMapper.class);
        var promotions = mock(OmsPromotionService.class);
        var coupons = mock(UmsMemberCouponService.class);
        var redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> values = mock(ValueOperations.class);
        Map<String, String> entries = new HashMap<>();
        when(redis.opsForValue()).thenReturn(values);
        doAnswer(call -> entries.put(call.getArgument(0), call.getArgument(1)))
                .when(values).set(anyString(), anyString(), eq(Duration.ofMinutes(5)));
        when(values.getAndDelete(anyString())).thenAnswer(call -> entries.remove((String) call.getArgument(0)));
        service = new CartProposalService(skus, products, promotions, coupons, cart, redis, new ObjectMapper());
        var sku = new PmsSkuStock();
        sku.setProductId(1L);
        sku.setPrice(BigDecimal.valueOf(100));
        sku.setStock(5);
        sku.setLockStock(2);
        when(skus.selectByPrimaryKey(2L)).thenReturn(sku);
        var product = new PmsProduct();
        product.setId(1L);
        product.setPublishStatus(1);
        product.setDeleteStatus(0);
        when(products.selectByPrimaryKey(1L)).thenReturn(product);
        line.setPrice(sku.getPrice());
        line.setReduceAmount(BigDecimal.TEN);
        when(promotions.calcCartPromotion(anyList())).thenReturn(List.of(line));
        when(coupons.listCartForMember(eq(7L), anyList(), eq(1))).thenReturn(List.of(coupon(5), coupon(20)));
    }

    private SmsCouponHistoryDetail coupon(int amount) {
        var coupon = new SmsCoupon();
        coupon.setAmount(BigDecimal.valueOf(amount));
        var detail = new SmsCouponHistoryDetail();
        detail.setCoupon(coupon);
        return detail;
    }

    @Test
    void quoteUsesBestCouponOnceAndRejectsLockedStock() {
        assertEquals(BigDecimal.valueOf(160), service.quote(7, 2, 2).payable());
        assertNull(service.quote(7, 2, 4));
        assertNull(service.quote(7, 2, 0));
        verifyNoInteractions(cart);
    }

    @Test
    void confirmationIsMemberScopedAndSingleUse() {
        var token = UUID.fromString(service.prepare(7, service.quote(7, 2, 2)).token());
        assertThrows(ResponseStatusException.class, () -> service.confirm(8, token));
        when(cart.add(any())).thenReturn(1);
        service.confirm(7, token);
        assertThrows(ResponseStatusException.class, () -> service.confirm(7, token));
        verify(cart).add(argThat(item -> item.getProductSkuId() == 2L && item.getQuantity() == 2));
    }

    @Test
    void changedPriceRequiresNewConsent() {
        var token = UUID.fromString(service.prepare(7, service.quote(7, 2, 1)).token());
        line.setPrice(BigDecimal.valueOf(120));
        assertThrows(ResponseStatusException.class, () -> service.confirm(7, token));
        verifyNoInteractions(cart);
    }

    @Test
    void toolTraceAndProposalRequireExplicitIntent() {
        var pending = new ArrayList<CartProposalService.Quote>();
        var tools = new ShoppingDecisionTools(new ShoppingCatalogTools(null, null), null, null, service, 7, pending);
        var quote = Arrays.stream(ToolCallbacks.from(tools))
                .filter(tool -> tool.getToolDefinition().name().equals("quoteSku")).findFirst().orElseThrow();
        var steps = new ArrayList<ShoppingAgentService.Step>();
        var callback = ShoppingAgentService.traced(quote, steps);
        String input = """
                {"skuId":2,"quantity":2,"requestCart":false}
                """;
        callback.call(input);
        assertTrue(pending.isEmpty());
        callback.call(input.replace("false", "true"));
        assertEquals(1, pending.size());
        assertEquals(2, steps.size());
        assertTrue(steps.stream().allMatch(step -> step.success() && step.tool().equals("quoteSku")));
        verifyNoInteractions(cart);
    }
}
