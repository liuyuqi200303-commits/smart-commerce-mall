package com.macro.mall.portal.controller;

import com.macro.mall.common.api.CommonResult;
import com.macro.mall.portal.flash.FlashSaleService;
import com.macro.mall.portal.service.UmsMemberService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/flash-sale")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "mall.flash-sale.enabled", havingValue = "true")
public class FlashSaleController {
    private final FlashSaleService flashSale;
    private final UmsMemberService members;

    @PostMapping("/orders")
    public CommonResult<Reservation> reserve(@Valid @RequestBody Claim request) {
        long memberId = members.getCurrentMember().getId();
        return CommonResult.success(new Reservation(
                flashSale.reserve(request.relationId(), memberId, request.skuId(), request.addressId())));
    }

    @GetMapping("/orders/{requestId}")
    public CommonResult<FlashSaleService.OrderStatus> status(@PathVariable UUID requestId) {
        return CommonResult.success(flashSale.status(requestId, members.getCurrentMember().getId()));
    }

    public record Claim(@NotNull @Positive Long relationId, @NotNull @Positive Long skuId,
                        @NotNull @Positive Long addressId) {
    }

    public record Reservation(String requestId) {
    }
}
