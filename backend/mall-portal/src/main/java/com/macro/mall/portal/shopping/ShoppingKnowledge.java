package com.macro.mall.portal.shopping;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@ConditionalOnProperty(name = "mall.shopping-agent.enabled", havingValue = "true")
public class ShoppingKnowledge {
    private final RestClient ai;
    private final RestClient es;
    private final String base;

    ShoppingKnowledge(@Value("${mall.shopping-agent.base-url}") String url,
                      @Value("${mall.shopping-agent.api-key:${OPENAI_API_KEY:}}") String key,
                      @Value("${MALL_KNOWLEDGE_ES:http://127.0.0.1:9200}") String elastic) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(4));
        factory.setReadTimeout(Duration.ofSeconds(12));
        this.base = url.replaceFirst("/compatible-mode/?$", "");
        ai = RestClient.builder().requestFactory(factory).defaultHeader("Authorization", "Bearer " + key).build();
        es = RestClient.builder().requestFactory(factory).baseUrl(elastic).build();
    }

    public record Passage(String source, int part, String text) {}

    private JsonNode post(RestClient client, String path, Object body) {
        return Objects.requireNonNull(client.post().uri(path).contentType(MediaType.APPLICATION_JSON)
                .body(body).retrieve().body(JsonNode.class));
    }

    private JsonNode search(Map<String, ?> query) {
        return post(es, "/mall-shopping-knowledge/_search", Map.of("query", query, "size", 12,
                "_source", List.of("source", "part", "text"))).required("hits").required("hits");
    }

    List<Passage> retrieve(String question) {
        if (question == null || question.isBlank() || question.length() > 500) return List.of();
        JsonNode vector = post(ai, base + "/compatible-mode/v1/embeddings",
                Map.of("model", "text-embedding-v4", "input", question, "dimensions", 512))
                .required("data").required(0).required("embedding");
        var lexical = search(Map.of("match", Map.of("text", question)));
        var semantic = search(Map.of("script_score", Map.of("query", Map.of("match_all", Map.of()),
                "script", Map.of("source", "cosineSimilarity(params.q, 'vector') + 1.0",
                        "params", Map.of("q", vector)))));
        Map<Passage, Double> ranks = new LinkedHashMap<>();
        for (var hits : List.of(lexical, semantic)) {
            int position = 0;
            for (var hit : hits) {
                var doc = hit.required("_source");
                var passage = new Passage(doc.required("source").asText(), doc.required("part").asInt(),
                        doc.required("text").asText());
                ranks.merge(passage, 1.0 / (60 + ++position), Double::sum);
            }
        }
        var candidates = ranks.entrySet().stream().sorted(Map.Entry.<Passage, Double>comparingByValue().reversed())
                .limit(10).map(Map.Entry::getKey).toList();
        if (candidates.isEmpty()) return List.of();
        var results = post(ai, base + "/compatible-api/v1/reranks", Map.of("model", "qwen3-rerank",
                "query", question, "documents", candidates.stream().map(Passage::text).toList(),
                "top_n", Math.min(3, candidates.size()))).required("results");
        List<Passage> selected = new ArrayList<>();
        for (var result : results) {
            if (result.required("relevance_score").asDouble() >= 0.15) {
                selected.add(candidates.get(result.required("index").asInt()));
            }
        }
        return selected;
    }
}
