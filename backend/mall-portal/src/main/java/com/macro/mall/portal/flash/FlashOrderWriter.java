package com.macro.mall.portal.flash;

import com.macro.mall.mapper.OmsOrderItemMapper;
import com.macro.mall.mapper.OmsOrderMapper;
import com.macro.mall.mapper.OmsOrderSettingMapper;
import com.macro.mall.mapper.PmsProductMapper;
import com.macro.mall.mapper.PmsSkuStockMapper;
import com.macro.mall.mapper.UmsMemberMapper;
import com.macro.mall.mapper.UmsMemberReceiveAddressMapper;
import com.macro.mall.model.OmsOrder;
import com.macro.mall.model.OmsOrderItem;
import com.macro.mall.model.OmsOrderSetting;
import com.macro.mall.model.PmsProduct;
import com.macro.mall.model.PmsSkuStock;
import com.macro.mall.model.UmsMember;
import com.macro.mall.model.UmsMemberReceiveAddress;
import com.macro.mall.portal.dao.PortalOrderDao;
import com.macro.mall.portal.flash.FlashSaleRecords.Request;
import com.macro.mall.portal.flash.FlashSaleRecords.Result;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Date;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FlashOrderWriter {
    private static final long REQUEST_WINDOW = Duration.ofMinutes(15).toMillis();
    private final FlashSaleRepository repository;
    private final PortalOrderDao portalOrderDao;
    private final OmsOrderMapper orders;
    private final OmsOrderItemMapper items;
    private final OmsOrderSettingMapper settings;
    private final PmsProductMapper products;
    private final PmsSkuStockMapper skus;
    private final UmsMemberMapper members;
    private final UmsMemberReceiveAddressMapper addresses;

    @Transactional
    public Result create(Request request) {
        Result prior = repository.lockRequest(request);
        if (!"PROCESSING".equals(prior.state())) {
            return prior;
        }
        if (System.currentTimeMillis() - request.acceptedAt() > REQUEST_WINDOW) {
            return reject(request, "REQUEST_EXPIRED");
        }
        UmsMember member = members.selectByPrimaryKey(request.memberId());
        UmsMemberReceiveAddress address = addresses.selectByPrimaryKey(request.addressId());
        PmsProduct product = products.selectByPrimaryKey(request.productId());
        PmsSkuStock sku = skus.selectByPrimaryKey(request.skuId());
        if (member == null || !Integer.valueOf(1).equals(member.getStatus()) || address == null
                || !Long.valueOf(request.memberId()).equals(address.getMemberId())) {
            return reject(request, "INVALID_ADDRESS_OR_MEMBER");
        }
        if (product == null || !Integer.valueOf(1).equals(product.getPublishStatus())
                || !Integer.valueOf(0).equals(product.getDeleteStatus()) || sku == null
                || !Long.valueOf(request.productId()).equals(sku.getProductId())) {
            return reject(request, "PRODUCT_UNAVAILABLE");
        }
        try {
            repository.claimMember(request);
        } catch (DuplicateKeyException duplicate) {
            return reject(request, "ALREADY_ORDERED");
        }
        if (portalOrderDao.reserveSkuStock(request.skuId(), 1) != 1) {
            return reject(request, "SKU_SOLD_OUT");
        }
        OmsOrderItem item = orderItem(request, product, sku);
        if (!repository.takeAllocation(request.relationId())) {
            portalOrderDao.releaseSkuStockLock(List.of(item));
            return reject(request, "ACTIVITY_SOLD_OUT");
        }
        OmsOrder order = order(request, member, address);
        orders.insertSelective(order);
        item.setOrderId(order.getId());
        item.setOrderSn(order.getOrderSn());
        items.insertSelective(item);
        repository.complete(request.id(), order.getId());
        return repository.find(request.id(), request.memberId());
    }

    private Result reject(Request request, String reason) {
        repository.reject(request.id(), reason);
        return repository.find(request.id(), request.memberId());
    }

    private OmsOrder order(Request request, UmsMember member, UmsMemberReceiveAddress address) {
        OmsOrder order = new OmsOrder();
        order.setOrderSn("F" + request.id().replace("-", ""));
        order.setMemberId(member.getId());
        order.setMemberUsername(member.getUsername());
        order.setCreateTime(new Date());
        order.setOrderType(1);
        order.setStatus(0);
        order.setPayType(0);
        order.setSourceType(1);
        order.setConfirmStatus(0);
        order.setDeleteStatus(0);
        order.setTotalAmount(request.price());
        order.setPayAmount(request.price());
        order.setFreightAmount(BigDecimal.ZERO);
        order.setPromotionAmount(BigDecimal.ZERO);
        order.setCouponAmount(BigDecimal.ZERO);
        order.setIntegrationAmount(BigDecimal.ZERO);
        order.setDiscountAmount(BigDecimal.ZERO);
        order.setIntegration(0);
        order.setGrowth(0);
        order.setPromotionInfo("限时秒杀");
        order.setReceiverName(address.getName());
        order.setReceiverPhone(address.getPhoneNumber());
        order.setReceiverPostCode(address.getPostCode());
        order.setReceiverProvince(address.getProvince());
        order.setReceiverCity(address.getCity());
        order.setReceiverRegion(address.getRegion());
        order.setReceiverDetailAddress(address.getDetailAddress());
        OmsOrderSetting setting = settings.selectByPrimaryKey(1L);
        if (setting != null) order.setAutoConfirmDay(setting.getConfirmOvertime());
        return order;
    }

    private OmsOrderItem orderItem(Request request, PmsProduct product, PmsSkuStock sku) {
        OmsOrderItem item = new OmsOrderItem();
        item.setProductId(product.getId());
        item.setProductName(product.getName());
        item.setProductBrand(product.getBrandName());
        item.setProductSn(product.getProductSn());
        item.setProductPic(sku.getPic() == null ? product.getPic() : sku.getPic());
        item.setProductCategoryId(product.getProductCategoryId());
        item.setProductSkuId(sku.getId());
        item.setProductSkuCode(sku.getSkuCode());
        item.setProductAttr(sku.getSpData());
        item.setProductQuantity(1);
        item.setProductPrice(request.price());
        item.setRealAmount(request.price());
        item.setPromotionName("限时秒杀");
        item.setPromotionAmount(BigDecimal.ZERO);
        item.setCouponAmount(BigDecimal.ZERO);
        item.setIntegrationAmount(BigDecimal.ZERO);
        item.setGiftIntegration(0);
        item.setGiftGrowth(0);
        return item;
    }
}
