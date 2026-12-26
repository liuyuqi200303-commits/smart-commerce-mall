package com.macro.mall.portal.shopping;

import com.macro.mall.mapper.PmsProductMapper;
import com.macro.mall.mapper.PmsSkuStockMapper;
import com.macro.mall.portal.service.UmsMemberCouponService;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import jakarta.annotation.PreDestroy;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.*;
import org.springframework.ai.mcp.SyncMcpToolCallback;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mall.shopping-agent.enabled", havingValue = "true")
public class CatalogMcp {
    private static final Set<String> PUBLIC_READS = Set.of("getProduct", "checkStock", "findProductCoupons");
    private final String secret;
    private final String endpoint;
    private McpSyncClient client;
    private Map<String, ToolCallback> discovered;

    CatalogMcp(@Value("${MALL_MCP_TOKEN:}") String token, @Value("${server.port}") int port) {
        secret = token.isBlank() ? UUID.randomUUID().toString() : token;
        endpoint = "http://127.0.0.1:" + port;
    }

    @Bean
    FilterRegistrationBean<Filter> protectCatalog() {
        FilterRegistrationBean<Filter> filter = new FilterRegistrationBean<>();
        filter.addUrlPatterns("/mcp", "/mcp/*");
        filter.setFilter((request, response, chain) -> {
            if (!secret.equals(((HttpServletRequest) request).getHeader("X-Mall-Mcp"))) {
                ((HttpServletResponse) response).sendError(403);
                return;
            }
            chain.doFilter(request, response);
        });
        return filter;
    }

    @Bean
    ToolCallbackProvider publicCatalog(ShoppingSearchClient search, PmsProductMapper products,
                                       PmsSkuStockMapper skus, UmsMemberCouponService coupons) {
        class Reads {
            private ShoppingCatalogTools catalog() {
                return new ShoppingCatalogTools(search, products);
            }

            @org.springframework.ai.tool.annotation.Tool(description = "Read a published product by ID")
            public ShoppingCatalogTools.Product getProduct(Long productId) {
                return catalog().getProduct(productId);
            }

            @org.springframework.ai.tool.annotation.Tool(description = "Check available stock by variant")
            public List<ShoppingDecisionTools.Variant> checkStock(Long productId) {
                return ShoppingDecisionTools.stock(catalog(), skus, productId);
            }

            @org.springframework.ai.tool.annotation.Tool(description = "Find product campaign coupons")
            public List<ShoppingDecisionTools.Offer> findProductCoupons(Long productId) {
                return ShoppingDecisionTools.offers(catalog(), coupons, productId);
            }
        }
        return () -> Arrays.stream(ToolCallbacks.from(new Reads()))
                .filter(tool -> PUBLIC_READS.contains(tool.getToolDefinition().name()))
                .toArray(ToolCallback[]::new);
    }

    private synchronized Map<String, ToolCallback> discover() {
        if (discovered != null) return discovered;
        var transport = HttpClientStreamableHttpTransport.builder(endpoint)
                .endpoint("/mcp").openConnectionOnStartup(false)
                .customizeRequest(builder -> builder.header("X-Mall-Mcp", secret)).build();
        var candidate = McpClient.sync(transport).requestTimeout(Duration.ofSeconds(8)).build();
        try {
            candidate.initialize();
            Map<String, ToolCallback> callbacks = new HashMap<>();
            for (var tool : candidate.listTools().tools()) {
                if (PUBLIC_READS.contains(tool.name())) {
                    callbacks.put(tool.name(), new SyncMcpToolCallback(candidate, tool));
                }
            }
            if (!callbacks.keySet().containsAll(PUBLIC_READS)) throw new IllegalStateException("Incomplete catalog");
            client = candidate;
            discovered = Map.copyOf(callbacks);
            return discovered;
        } catch (RuntimeException e) {
            candidate.close();
            throw e;
        }
    }

    ToolCallback route(ToolCallback local, ShoppingCatalogTools budget) {
        String name = local.getToolDefinition().name();
        if (!PUBLIC_READS.contains(name)) return local;
        return new ToolCallback() {
            public org.springframework.ai.tool.definition.ToolDefinition getToolDefinition() {
                return local.getToolDefinition();
            }

            public String call(String input) {
                budget.countCall();
                return discover().get(name).call(input);
            }
        };
    }

    @PreDestroy
    void close() {
        if (client != null) client.close();
    }
}
