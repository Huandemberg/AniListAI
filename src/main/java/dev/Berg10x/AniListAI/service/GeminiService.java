package dev.Berg10x.AniListAI.service;

import dev.Berg10x.AniListAI.model.AnimeItem;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class GeminiService {

    private final WebClient webClient;

    @Value("${gemini.api.key}")
    private String apiKey;

    public GeminiService(WebClient webClient) {
        this.webClient = webClient;
    }

    public Mono<String> gererateAniList(List<AnimeItem> animeItems) {

        String animes = animeItems.stream()
                .map(item -> String.format("%s - Demography: %s, QuantityEp: %d",
                        item.getName(), item.getDemography(), item.getQuantityEp()))
                .collect(Collectors.joining("\n"));

        String prompt = "Me sugira uma lista de 4 animes baseado na lista de animes que irei passar a seguir: \n" + animes;
        Map<String, Object> requestBody = Map.of(
                "contents", List.of(
                        Map.of(
                                "parts", List.of(
                                        Map.of("text", prompt)
                                )
                        )
                )

        );
        return webClient.post()
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header("x-goog-api-key",apiKey)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(Map.class)
                .map(response -> {
                    var candidates = (List<Map<String, Object>>) response.get("candidates");
                    if(candidates != null && !candidates.isEmpty()){
                        var content = (Map<String, Object>) candidates.get(0).get("content");
                        if (content != null && !content.isEmpty()){
                            var parts = (List<Map<String, Object>>) content.get("parts");
                            Object text = parts.get(0).get("text");
                            if (text != null) {
                                return text.toString();
                            }
                        }
                    }
                    return "Nenhuma recomendação foi gerada";
                });
    }

}
