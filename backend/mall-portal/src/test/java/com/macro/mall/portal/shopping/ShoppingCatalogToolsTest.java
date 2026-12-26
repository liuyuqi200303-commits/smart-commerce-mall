package com.macro.mall.portal.shopping;

import com.macro.mall.common.api.CommonPage;
import com.macro.mall.common.api.CommonResult;
import com.macro.mall.mapper.PmsProductMapper;
import com.macro.mall.model.PmsProduct;
import com.macro.mall.model.PmsProductExample;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShoppingCatalogToolsTest {
    private final ShoppingSearchClient search = mock(ShoppingSearchClient.class);
    private final PmsProductMapper mapper = mock(PmsProductMapper.class);
    private final ShoppingCatalogTools tools = new ShoppingCatalogTools(search, mapper);

    @Test
    void searchUsesCurrentCatalogAndPreservesSearchRanking() {
        CommonPage<ShoppingSearchClient.SearchHit> page = new CommonPage<>();
        page.setList(List.of(new ShoppingSearchClient.SearchHit(3L),
                new ShoppingSearchClient.SearchHit(1L), new ShoppingSearchClient.SearchHit(2L)));
        when(search.search("耳机", 30)).thenReturn(CommonResult.success(page));
        when(mapper.selectByExample(any())).thenReturn(List.of(product(2L, 1), product(3L, 1)));

        BigDecimal budget = new BigDecimal("300");
        assertThat(tools.searchProducts("耳机", budget, "Acme"))
                .extracting(ShoppingCatalogTools.Product::id)
                .containsExactly(3L, 2L);

        ArgumentCaptor<PmsProductExample> query = ArgumentCaptor.forClass(PmsProductExample.class);
        verify(mapper).selectByExample(query.capture());
        List<PmsProductExample.Criterion> criteria = query.getValue().getOredCriteria().get(0).getAllCriteria();
        assertThat(criteria).anyMatch(condition -> condition.getCondition().equals("price <=")
                && condition.getValue().equals(budget));
        assertThat(criteria).anyMatch(condition -> condition.getCondition().equals("publish_status =")
                && condition.getValue().equals(1));
        assertThat(criteria).anyMatch(condition -> condition.getCondition().equals("delete_status =")
                && condition.getValue().equals(0));
    }

    @Test
    void productDetailDoesNotReturnUnpublishedProducts() {
        when(mapper.selectByPrimaryKey(9L)).thenReturn(product(9L, 0));

        assertThat(tools.getProduct(9L)).isNull();
    }

    @Test
    void graphChecksTotalAndClearsStaleCards() throws Exception {
        CommonPage<ShoppingSearchClient.SearchHit> page = new CommonPage<>();
        page.setList(List.of(new ShoppingSearchClient.SearchHit(1L), new ShoppingSearchClient.SearchHit(2L)));
        when(search.search("耳机", 30)).thenReturn(CommonResult.success(page));
        when(search.search("手机", 30)).thenReturn(CommonResult.success(page));
        var phone = product(2, 1);
        phone.setName("手机");
        when(mapper.selectByExample(any())).thenReturn(List.of(product(1, 1), phone));
        var graph = new ShoppingWorkflow(tools, search, mapper, null, Runnable::run);
        var terms = List.of("耳机", "手机");
        assertThat(graph.planBundle(terms, BigDecimal.valueOf(398)).status()).isEqualTo("OK");
        assertThat(tools.products()).hasSize(2);
        assertThat(graph.planBundle(terms, BigDecimal.valueOf(397)).status()).isEqualTo("OVER_BUDGET");
        assertThat(tools.products()).isEmpty();
    }

    private PmsProduct product(long id, int publishStatus) {
        PmsProduct product = new PmsProduct();
        product.setId(id);
        product.setName("无线耳机");
        product.setBrandName("Acme");
        product.setPrice(new BigDecimal("199"));
        product.setDeleteStatus(0);
        product.setPublishStatus(publishStatus);
        return product;
    }
}
