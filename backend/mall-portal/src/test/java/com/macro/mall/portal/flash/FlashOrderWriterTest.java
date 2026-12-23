package com.macro.mall.portal.flash;

import com.macro.mall.mapper.OmsOrderItemMapper;
import com.macro.mall.mapper.OmsOrderMapper;
import com.macro.mall.mapper.OmsOrderSettingMapper;
import com.macro.mall.mapper.PmsProductMapper;
import com.macro.mall.mapper.PmsSkuStockMapper;
import com.macro.mall.mapper.UmsMemberMapper;
import com.macro.mall.mapper.UmsMemberReceiveAddressMapper;
import com.macro.mall.model.OmsOrder;
import com.macro.mall.model.PmsProduct;
import com.macro.mall.model.PmsSkuStock;
import com.macro.mall.model.UmsMember;
import com.macro.mall.model.UmsMemberReceiveAddress;
import com.macro.mall.portal.dao.PortalOrderDao;
import com.macro.mall.portal.flash.FlashSaleRecords.Request;
import com.macro.mall.portal.flash.FlashSaleRecords.Result;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FlashOrderWriterTest {
    @Mock FlashSaleRepository repository;
    @Mock PortalOrderDao stock;
    @Mock OmsOrderMapper orders;
    @Mock OmsOrderItemMapper items;
    @Mock OmsOrderSettingMapper settings;
    @Mock PmsProductMapper products;
    @Mock PmsSkuStockMapper skus;
    @Mock UmsMemberMapper members;
    @Mock UmsMemberReceiveAddressMapper addresses;
    @InjectMocks FlashOrderWriter writer;

    private final Request request = new Request("9dbb7482-80ad-4636-8dfc-919785905dfd", 1, 2, 3, 4, 5,
            new BigDecimal("99.00"), System.currentTimeMillis());

    @Test
    void redeliveryDoesNotCreateAnotherOrderOrTouchStock() {
        Result existing = result("CREATED", 90L, null);
        when(repository.lockRequest(request)).thenReturn(existing);
        assertThat(writer.create(request)).isEqualTo(existing);
        verifyNoInteractions(orders, items, stock);
    }

    @Test
    void sqlPurchaseUniquenessRejectsAnotherReservationForSameMember() {
        validProductAndMember();
        doThrow(new DuplicateKeyException("one order per member")).when(repository).claimMember(request);
        when(repository.find(request.id(), 2)).thenReturn(result("REJECTED", null, "ALREADY_ORDERED"));

        assertThat(writer.create(request).reason()).isEqualTo("ALREADY_ORDERED");
        verify(repository).reject(request.id(), "ALREADY_ORDERED");
        verifyNoInteractions(orders, items, stock);
    }

    @Test
    void emptyActivityAllocationReleasesTheSkuReservation() {
        validProductAndMember();
        when(stock.reserveSkuStock(3, 1)).thenReturn(1);
        when(repository.find(request.id(), 2)).thenReturn(result("REJECTED", null, "ACTIVITY_SOLD_OUT"));

        assertThat(writer.create(request).reason()).isEqualTo("ACTIVITY_SOLD_OUT");
        verify(stock).releaseSkuStockLock(any());
        verify(repository).reject(request.id(), "ACTIVITY_SOLD_OUT");
        verifyNoInteractions(orders, items);
    }

    @Test
    void createsPayableMallOrderAtActivityPrice() {
        validProductAndMember();
        when(stock.reserveSkuStock(3, 1)).thenReturn(1);
        when(repository.takeAllocation(1)).thenReturn(true);
        when(repository.find(request.id(), 2)).thenReturn(result("CREATED", 90L, null));
        doAnswer(call -> {
            OmsOrder order = call.getArgument(0);
            assertThat(order.getStatus()).isZero();
            assertThat(order.getOrderType()).isEqualTo(1);
            assertThat(order.getPayAmount()).isEqualByComparingTo("99.00");
            order.setId(90L);
            return 1;
        }).when(orders).insertSelective(any());

        assertThat(writer.create(request).orderId()).isEqualTo(90L);
        verify(items).insertSelective(any());
        verify(repository).complete(request.id(), 90L);
    }

    private void validProductAndMember() {
        when(repository.lockRequest(request)).thenReturn(result("PROCESSING", null, null));
        UmsMember member = new UmsMember();
        member.setId(2L);
        member.setStatus(1);
        when(members.selectByPrimaryKey(2L)).thenReturn(member);
        UmsMemberReceiveAddress address = new UmsMemberReceiveAddress();
        address.setMemberId(2L);
        when(addresses.selectByPrimaryKey(4L)).thenReturn(address);
        PmsProduct product = new PmsProduct();
        product.setId(5L);
        product.setPublishStatus(1);
        product.setDeleteStatus(0);
        when(products.selectByPrimaryKey(5L)).thenReturn(product);
        PmsSkuStock sku = new PmsSkuStock();
        sku.setId(3L);
        sku.setProductId(5L);
        when(skus.selectByPrimaryKey(3L)).thenReturn(sku);
    }

    private Result result(String state, Long orderId, String reason) {
        return new Result(request.id(), 1, 2, orderId, state, reason);
    }
}
