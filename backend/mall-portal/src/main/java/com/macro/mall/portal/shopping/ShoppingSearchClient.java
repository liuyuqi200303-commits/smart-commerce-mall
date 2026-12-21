package com.macro.mall.portal.shopping;

import com.macro.mall.common.api.CommonPage;
import com.macro.mall.common.api.CommonResult;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "mall-search", contextId = "shoppingSearchClient")
public interface ShoppingSearchClient {
    @GetMapping("/esProduct/search")
    CommonResult<CommonPage<SearchHit>> search(
            @RequestParam("keyword") String keyword,
            @RequestParam("pageSize") int pageSize);

    record SearchHit(Long id) {
    }
}
