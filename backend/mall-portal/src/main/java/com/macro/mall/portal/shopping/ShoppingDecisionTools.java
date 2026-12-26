package com.macro.mall.portal.shopping;

import com.macro.mall.mapper.PmsSkuStockMapper;
import com.macro.mall.model.PmsSkuStockExample;
import com.macro.mall.portal.service.UmsMemberCouponService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;

@RequiredArgsConstructor
public class ShoppingDecisionTools {
    private final ShoppingCatalogTools catalog;
    private final PmsSkuStockMapper skus;
    private final UmsMemberCouponService coupons;

    private final CartProposalService pricing;
    private final long memberId;
    private final java.util.List<CartProposalService.Quote> pending;

    @Tool(description = "Calculate a standalone SKU price with promotion and best owned eligible coupon. Set requestCart only for explicit add-to-cart intent. Never executes a cart write.")
    public CartProposalService.Quote quoteSku(long skuId, int quantity, boolean requestCart) {
        catalog.countCall();
        var quote = pricing.quote(memberId, skuId, quantity);
        if (requestCart && quote != null && !pending.contains(quote)) pending.add(quote);
        return quote;
    }

    @Tool(description = "Compare current summaries and listed prices of two to four mall product IDs.")
    public List<ShoppingCatalogTools.Product> compareProducts(List<Long> productIds) {
        catalog.countCall();
        if (productIds == null || productIds.size() < 2 || productIds.size() > 4) {
            return List.of();
        }
        return productIds.stream().distinct().map(catalog::lookup).filter(Objects::nonNull).toList();
    }

    @Tool(description = "Check available inventory by variant for a published mall product ID.")
    public List<Variant> checkStock(Long productId) {
        catalog.countCall();
        return stock(catalog, skus, productId);
    }

    static List<Variant> stock(ShoppingCatalogTools catalog, PmsSkuStockMapper skus, Long productId) {
        if (catalog.lookup(productId) == null) return List.of();
        PmsSkuStockExample example = new PmsSkuStockExample();
        example.createCriteria().andProductIdEqualTo(productId);
        return skus.selectByExample(example).stream().limit(20)
                .map(sku -> new Variant(sku.getId(), sku.getSpData(), sku.getPrice(),
                        Math.max(0, Objects.requireNonNullElse(sku.getStock(), 0)
                                - Objects.requireNonNullElse(sku.getLockStock(), 0))))
                .toList();
    }

    @Tool(description = "List related campaign coupons for a product ID. Ownership and checkout eligibility are unknown.")
    public List<Offer> findProductCoupons(Long productId) {
        catalog.countCall();
        return offers(catalog, coupons, productId);
    }

    static List<Offer> offers(ShoppingCatalogTools catalog, UmsMemberCouponService coupons, Long productId) {
        if (catalog.lookup(productId) == null) return List.of();
        return coupons.listByProduct(productId).stream().limit(10)
                .map(coupon -> new Offer(coupon.getName(), coupon.getMinPoint(), coupon.getAmount()))
                .toList();
    }

    public record Variant(Long skuId, String specifications, BigDecimal price, int available) {}
    public record Offer(String name, BigDecimal minimumSpend, BigDecimal discount) {}
}
