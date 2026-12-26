package com.macro.mall.portal.shopping;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.macro.mall.mapper.PmsProductMapper;
import com.macro.mall.mapper.PmsSkuStockMapper;
import com.macro.mall.model.OmsCartItem;
import com.macro.mall.model.SmsCoupon;
import com.macro.mall.portal.service.OmsCartItemService;
import com.macro.mall.portal.service.OmsPromotionService;
import com.macro.mall.portal.service.UmsMemberCouponService;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "mall.shopping-agent.enabled", havingValue = "true")
public class CartProposalService {
    private final PmsSkuStockMapper skus;
    private final PmsProductMapper products;
    private final OmsPromotionService promotions;
    private final UmsMemberCouponService coupons;
    private final OmsCartItemService cart;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public record Quote(long productId, long skuId, String name, String specs, int quantity,
                        BigDecimal subtotal, BigDecimal promotion, BigDecimal discount,
                        String coupon, BigDecimal payable) {}
    public record Proposal(String token, Quote quote) {}
    private record Preview(Quote quote, OmsCartItem item, int available) {}

    Quote quote(long member, long skuId, int quantity) {
        Preview preview = calculate(member, skuId, quantity);
        return preview == null ? null : preview.quote();
    }

    private Preview calculate(long member, long skuId, int quantity) {
        if (skuId <= 0 || quantity < 1 || quantity > 99) return null;
        var sku = skus.selectByPrimaryKey(skuId);
        if (sku == null || sku.getStock() == null || sku.getPrice() == null) return null;
        int available = sku.getStock() - (sku.getLockStock() == null ? 0 : sku.getLockStock());
        if (available < quantity) return null;
        var product = products.selectByPrimaryKey(sku.getProductId());
        if (product == null || !Integer.valueOf(1).equals(product.getPublishStatus())
                || !Integer.valueOf(0).equals(product.getDeleteStatus())) return null;
        OmsCartItem item = new OmsCartItem();
        item.setProductId(product.getId());
        item.setProductSkuId(skuId);
        item.setProductSkuCode(sku.getSkuCode());
        item.setProductCategoryId(product.getProductCategoryId());
        item.setProductAttr(sku.getSpData());
        item.setProductBrand(product.getBrandName());
        item.setProductSn(product.getProductSn());
        item.setProductName(product.getName());
        item.setProductSubTitle(product.getSubTitle());
        item.setProductPic(product.getPic());
        item.setPrice(sku.getPrice());
        item.setQuantity(quantity);
        var lines = promotions.calcCartPromotion(List.of(item));
        if (lines.size() != 1) return null;
        var line = lines.get(0);
        BigDecimal subtotal = line.getPrice().multiply(BigDecimal.valueOf(quantity));
        BigDecimal reduction = line.getReduceAmount().multiply(BigDecimal.valueOf(quantity));
        BigDecimal net = subtotal.subtract(reduction).max(BigDecimal.ZERO);
        var best = coupons.listCartForMember(member, lines, 1).stream().map(entry -> entry.getCoupon())
                .filter(coupon -> coupon.getAmount() != null && coupon.getAmount().signum() > 0)
                .max(Comparator.comparing(SmsCoupon::getAmount)).orElse(null);
        BigDecimal discount = best == null ? BigDecimal.ZERO : best.getAmount().min(net);
        Quote quote = new Quote(product.getId(), skuId, product.getName(), sku.getSpData(), quantity,
                subtotal, reduction, discount, best == null ? null : best.getName(), net.subtract(discount));
        return new Preview(quote, item, available);
    }

    private String key(long member, String token) {
        return "mall:shopping:cart:" + member + ":" + token;
    }

    private String encode(Quote quote) {
        try {
            return json.writeValueAsString(quote);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    Proposal prepare(long member, Quote quote) {
        String token = UUID.randomUUID().toString();
        redis.opsForValue().set(key(member, token), encode(quote), Duration.ofMinutes(5));
        return new Proposal(token, quote);
    }

    @Transactional
    public void confirm(long member, UUID token) {
        String payload = redis.opsForValue().getAndDelete(key(member, token.toString()));
        if (payload == null) throw new ResponseStatusException(HttpStatus.CONFLICT, "确认已失效，请重新询价");
        Quote original;
        try {
            original = json.readValue(payload, Quote.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        Preview current = calculate(member, original.skuId(), original.quantity());
        if (current == null || !encode(current.quote()).equals(payload)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "商品、价格或库存有变，请重新询价");
        }
        long existing = cart.list(member).stream()
                .filter(item -> Long.valueOf(original.skuId()).equals(item.getProductSkuId()))
                .mapToLong(OmsCartItem::getQuantity).sum();
        if (existing + original.quantity() > current.available() || cart.add(current.item()) != 1) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "加购失败，请检查购物车数量及库存");
        }
    }
}
