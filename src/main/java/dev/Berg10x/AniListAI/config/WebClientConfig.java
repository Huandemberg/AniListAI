package dev.Berg10x.AniListAI.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

    @Value("${gemini.api.url}")
    private String geminiUrl;

    @Value("${mal.api.url}")
    private String malUrl;

    @Bean
    public WebClient.Builder webClientBuilder(){
        return WebClient.builder();
    }

    @Bean
    @Primary
    public WebClient webClient(WebClient.Builder builder){

        return builder.clone().baseUrl(geminiUrl).build();

    }

    @Bean
    public WebClient malWebClient(WebClient.Builder builder){

        return builder.clone().baseUrl(malUrl).build();

    }

}
