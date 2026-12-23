package com.macro.mall.portal.shopping;

import java.time.Duration;
import java.util.Map;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "mall.shopping-agent.enabled", havingValue = "true")
class ShoppingAgentConfiguration {
    @Bean
    ChatClient shoppingChatClient(
            @Value("${mall.shopping-agent.api-key:${OPENAI_API_KEY:}}") String apiKey,
            @Value("${mall.shopping-agent.base-url:https://api.openai.com}") String baseUrl,
            @Value("${mall.shopping-agent.model:gpt-4o-mini}") String model,
            @Value("${mall.shopping-agent.enable-thinking:#{null}}") Boolean enableThinking) {
        if (apiKey.isBlank()) {
            throw new IllegalStateException("Shopping Agent requires OPENAI_API_KEY or mall.shopping-agent.api-key");
        }
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(20));
        OpenAiApi api = OpenAiApi.builder()
                .apiKey(apiKey)
                .baseUrl(baseUrl)
                .restClientBuilder(RestClient.builder().requestFactory(requestFactory))
                .build();
        OpenAiChatOptions.Builder options = OpenAiChatOptions.builder().model(model);
        if (enableThinking != null) {
            options.extraBody(Map.of("enable_thinking", enableThinking));
        }
        OpenAiChatModel chatModel = OpenAiChatModel.builder()
                .openAiApi(api)
                .defaultOptions(options.build())
                .retryTemplate(RetryTemplate.builder().maxAttempts(1).build())
                .build();
        return ChatClient.builder(chatModel).build();
    }
}
