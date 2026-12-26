package com.macro.mall.portal.controller.shopping;

import com.macro.mall.common.api.CommonResult;
import com.macro.mall.portal.shopping.ShoppingAgentService;
import com.macro.mall.portal.shopping.CartProposalService;
import java.util.UUID;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;
import org.springframework.web.bind.annotation.PathVariable;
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

    private final CartProposalService proposals;

    @PostMapping("/cart/confirm/{token}")
    public CommonResult<Boolean> confirm(@PathVariable UUID token) {
        StpMemberUtil.checkLogin();
        proposals.confirm(StpMemberUtil.getLoginIdAsLong(), token);
        return CommonResult.success(true);
    }

    @PostMapping(value = "/chat/stream", produces = "text/event-stream")
    public Flux<ServerSentEvent<Object>> stream(@Valid @RequestBody ShoppingAgentService.Request request) {
        return shoppingAgentService.stream(request, StpMemberUtil.getLoginIdAsLong());
    }

    @PostMapping("/chat")
    public CommonResult<ShoppingAgentService.Reply> chat(@Valid @RequestBody ShoppingAgentService.Request request) {
        StpMemberUtil.checkLogin();
        return CommonResult.success(shoppingAgentService.chat(request, StpMemberUtil.getLoginIdAsLong()));
    }
}
