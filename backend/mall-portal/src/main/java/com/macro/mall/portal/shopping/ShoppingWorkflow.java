package com.macro.mall.portal.shopping;

import com.alibaba.cloud.ai.graph.StateGraph;
import static com.alibaba.cloud.ai.graph.action.AsyncNodeAction.node_async;
import com.macro.mall.mapper.PmsProductMapper;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.tool.annotation.Tool;
import com.macro.mall.portal.shopping.ShoppingCatalogTools.Product;

@RequiredArgsConstructor
public class ShoppingWorkflow {
    private final ShoppingCatalogTools catalog;
    private final ShoppingSearchClient search;
    private final PmsProductMapper products;
    private final ShoppingKnowledge knowledge;
    private final Executor executor;

    @Tool(description = "Find documented instructions or policies. Cite source and part. Empty means no evidence.")
    public List<ShoppingKnowledge.Passage> searchKnowledge(String question) {
        catalog.countCall();
        return knowledge.retrieve(question);
    }

    public record Bundle(String status, List<Product> items, BigDecimal total) {}

    @Tool(description = "Plan a bundle under a total CNY budget. Split the request into two to four distinct category keywords. No purchase or cart changes.")
    public Bundle planBundle(List<String> keywords, BigDecimal budget) throws Exception {
        catalog.countCall();
        if (keywords == null || keywords.size() < 2 || keywords.size() > 4 || budget == null
                || budget.signum() <= 0 || keywords.stream().anyMatch(k -> k == null || k.isBlank() || k.length() > 60)) {
            return new Bundle("INVALID", List.of(), BigDecimal.ZERO);
        }
        var groups = new ArrayList<List<Product>>();
        var result = new ArrayList<Bundle>();
        var graph = new StateGraph()
                .addNode("split", node_async(state -> Map.of("terms", keywords.stream().map(String::strip).distinct().toList())))
                .addNode("retrieve", node_async(state -> {
                    List<String> terms = state.<List<String>>value("terms").orElseThrow();
                    var tasks = terms.stream().map(term -> CompletableFuture.supplyAsync(() ->
                            new ShoppingCatalogTools(search, products).searchProducts(term, null, null).stream()
                                    .filter(item -> item.name().contains(term)).toList(), executor)
                            .orTimeout(10, TimeUnit.SECONDS)).toList();
                    tasks.forEach(task -> groups.add(task.join()));
                    return Map.of("groupCount", groups.size());
                }))
                .addNode("budget", node_async(state -> {
                    Bundle bundle = groups.size() == keywords.size() ? choose(groups, budget)
                            : new Bundle("INVALID", List.of(), BigDecimal.ZERO);
                    result.add(bundle);
                    return Map.of("status", bundle.status());
                }))
                .addEdge(StateGraph.START, "split").addEdge("split", "retrieve")
                .addEdge("retrieve", "budget").addEdge("budget", StateGraph.END).compile();
        graph.invoke(Map.of("budget", budget));
        Bundle bundle = result.get(0);
        catalog.showBundle(bundle.items());
        return bundle;
    }

    static Bundle choose(List<List<Product>> groups, BigDecimal budget) {
        List<Bundle> choices = new ArrayList<>();
        collect(groups, new ArrayList<>(), BigDecimal.ZERO, choices);
        var best = choices.stream().min(Comparator.comparing(Bundle::total));
        if (best.isEmpty()) return new Bundle("MISSING", List.of(), BigDecimal.ZERO);
        return best.get().total().compareTo(budget) <= 0 ? best.get()
                : new Bundle("OVER_BUDGET", List.of(), best.get().total());
    }

    private static void collect(List<List<Product>> groups, List<Product> chosen, BigDecimal sum, List<Bundle> out) {
        if (chosen.size() == groups.size()) {
            out.add(new Bundle("OK", List.copyOf(chosen), sum));
            return;
        }
        for (Product item : groups.get(chosen.size())) {
            if (chosen.stream().anyMatch(other -> other.id().equals(item.id()))) continue;
            chosen.add(item);
            collect(groups, chosen, sum.add(item.price()), out);
            chosen.remove(chosen.size() - 1);
        }
    }
}
