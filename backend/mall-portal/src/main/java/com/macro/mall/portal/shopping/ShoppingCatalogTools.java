package com.macro.mall.portal.shopping;

import com.macro.mall.common.api.CommonPage;
import com.macro.mall.common.api.CommonResult;
import com.macro.mall.common.api.ResultCode;
import com.macro.mall.mapper.PmsProductMapper;
import com.macro.mall.model.PmsProduct;
import com.macro.mall.model.PmsProductExample;
import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class ShoppingCatalogTools {
    private final ShoppingSearchClient searchClient;
    private final PmsProductMapper productMapper;
    private int calls;

    synchronized void countCall() {
        if (++calls > 8) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "查询次数过多，请缩小查询范围");
        }
    }

    private List<Product> products = List.of();

    ShoppingCatalogTools(ShoppingSearchClient searchClient, PmsProductMapper productMapper) {
        this.searchClient = searchClient;
        this.productMapper = productMapper;
    }

    @Tool(description = "Search the mall for published products. Use plain product keywords and pass price and brand separately.")
    public List<Product> searchProducts(
            @ToolParam(description = "Short product name or category keywords") String keyword,
            @ToolParam(required = false, description = "Maximum advertised price in CNY, inclusive") BigDecimal maxPrice,
            @ToolParam(required = false, description = "Required brand name if specified by the customer") String brand) {
        countCall();
        if (keyword == null || keyword.isBlank() || keyword.length() > 100
                || (maxPrice != null && maxPrice.signum() < 0) || (brand != null && brand.length() > 60)) {
            throw new IllegalArgumentException("Invalid catalog search parameters");
        }
        String brandFilter = brand == null ? "" : brand.strip().toLowerCase(Locale.ROOT);
        CommonResult<CommonPage<ShoppingSearchClient.SearchHit>> result = searchClient.search(keyword.strip(), 30);
        if (result == null || result.getCode() != ResultCode.SUCCESS.getCode()
                || result.getData() == null || result.getData().getList() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "商品检索服务暂不可用");
        }
        List<Long> ids = result.getData().getList().stream()
                .map(ShoppingSearchClient.SearchHit::id)
                .filter(id -> id != null && id > 0)
                .distinct()
                .limit(30)
                .toList();
        if (ids.isEmpty()) {
            products = List.of();
            return products;
        }
        PmsProductExample example = new PmsProductExample();
        PmsProductExample.Criteria criteria = example.createCriteria()
                .andIdIn(ids)
                .andDeleteStatusEqualTo(0)
                .andPublishStatusEqualTo(1)
                .andPriceIsNotNull();
        if (maxPrice != null) {
            criteria.andPriceLessThanOrEqualTo(maxPrice);
        }
        Map<Long, PmsProduct> byId = productMapper.selectByExample(example).stream()
                .collect(Collectors.toMap(PmsProduct::getId, Function.identity()));
        products = ids.stream()
                .map(byId::get)
                .filter(product -> product != null && (brandFilter.isEmpty()
                        || (product.getBrandName() != null
                        && product.getBrandName().toLowerCase(Locale.ROOT).contains(brandFilter))))
                .map(Product::from)
                .limit(6)
                .toList();
        return products;
    }

    @Tool(description = "Read the current public product summary for a known mall product ID.")
    public Product getProduct(@ToolParam(description = "Mall product ID") Long productId) {
        countCall();
        return lookup(productId);
    }

    Product lookup(Long productId) {
        PmsProduct product = productId == null ? null : productMapper.selectByPrimaryKey(productId);
        if (product == null || !Integer.valueOf(0).equals(product.getDeleteStatus())
                || !Integer.valueOf(1).equals(product.getPublishStatus()) || product.getPrice() == null) {
            return null;
        }
        return Product.from(product);
    }

    void showBundle(List<Product> items) {
        products = List.copyOf(items);
    }

    List<Product> products() {
        return products;
    }

    public record Product(Long id, String name, String brandName, String subtitle, BigDecimal price, String imageUrl) {
        static Product from(PmsProduct product) {
            return new Product(product.getId(), product.getName(), product.getBrandName(),
                    product.getSubTitle(), product.getPrice(), product.getPic());
        }
    }
}
