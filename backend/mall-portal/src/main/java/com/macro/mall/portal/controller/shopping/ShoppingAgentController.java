package com.macro.mall.portal.controller.shopping;

import com.macro.mall.common.api.CommonResult;
import com.macro.mall.portal.shopping.ShoppingAgentService;
import com.macro.mall.portal.util.StpMemberUtil;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/shopping-agent")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "mall.shopping-agent.enabled", havingValue = "true")
public class ShoppingAgentController {
    private final ShoppingAgentService shoppingAgentService;

    @PostMapping("/chat")
    public CommonResult<ShoppingAgentService.Reply> chat(@Valid @RequestBody ShoppingAgentService.Request request) {
        StpMemberUtil.checkLogin();
        return CommonResult.success(shoppingAgentService.chat(request, StpMemberUtil.getLoginIdAsLong()));
    }
}
