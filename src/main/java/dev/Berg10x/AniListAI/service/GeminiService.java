package dev.Berg10x.AniListAI.service;

import dev.Berg10x.AniListAI.dto.RecommendationRequest.SelectedAnime;
import dev.Berg10x.AniListAI.dto.RecommendationResponse;
import dev.Berg10x.AniListAI.dto.UserAnimeDto;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.text.Normalizer;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class GeminiService {

    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);

    private final WebClient webClient;

    @Value("${gemini.api.key}")
    private String apiKey;

    /** Modelos tentados em ordem; se um estiver sobrecarregado (503/429) ou não existir (404), usa o próximo. */
    @Value("${gemini.api.models}")
    private List<String> models;

    /** Quantidade de animes que o Gemini deve recomendar. */
    private static final int RECOMMENDATION_COUNT = 4;

    /** Recomendações extras pedidas ao usar a lista do MAL, para repor as que já estiverem na lista. */
    private static final int USER_LIST_EXTRA = 4;

    /**
     * Formato da resposta exigido do Gemini (structured output), para que o
     * frontend receba uma lista pronta em vez de texto livre.
     */
    private static final Map<String, Object> RESPONSE_SCHEMA = Map.of(
            "type", "OBJECT",
            "properties", Map.of(
                    "recommendations", Map.of(
                            "type", "ARRAY",
                            "items", Map.of(
                                    "type", "OBJECT",
                                    "properties", Map.of(
                                            "name", Map.of("type", "STRING"),
                                            "demography", Map.of(
                                                    "type", "STRING",
                                                    "enum", List.of("SHONEN", "SEINEN", "SHOUJO", "JOSEI"),
                                                    "nullable", true),
                                            "reason", Map.of("type", "STRING")
                                    ),
                                    "required", List.of("name", "reason")
                            )
                    )
            ),
            "required", List.of("recommendations")
    );

    private final ObjectMapper objectMapper;

    public GeminiService(WebClient webClient, ObjectMapper objectMapper) {
        this.webClient = webClient;
        this.objectMapper = objectMapper;
    }

    /** Recomendação a partir dos animes escolhidos pelo usuário (por exemplo, vindos da busca do MAL). */
    public Mono<RecommendationResponse> recommend(List<SelectedAnime> selected) {

        String animes = selected.stream()
                .map(item -> String.format("- %s (demografia: %s, episódios: %s)",
                        item.name(),
                        item.demography() != null ? item.demography() : "desconhecida",
                        item.quantityEp() != null && item.quantityEp() > 0 ? item.quantityEp() : "desconhecido"))
                .collect(Collectors.joining("\n"));

        String prompt = """
                Com base nos animes que eu gosto, listados abaixo, me recomende %d animes diferentes \
                (não repita nenhum da lista). Para cada um, informe o nome como aparece no MyAnimeList, \
                a demografia e um motivo curto, em português, explicando a relação com os animes que eu gosto.

                %s
                """.formatted(RECOMMENDATION_COUNT, animes);

        return generate(prompt);
    }

    /**
     * Recomendação a partir da lista de um usuário do MyAnimeList.
     *
     * @param base  animes que representam o gosto do usuário (a lista inteira ou só os de nota alta)
     * @param known todos os animes da lista do usuário, que não devem ser recomendados
     */
    public Mono<RecommendationResponse> recommendFromUserList(List<UserAnimeDto> base, List<UserAnimeDto> known) {

        String animes = base.stream()
                .map(item -> String.format("- %s (nota: %s, status: %s, demografia: %s)",
                        item.name(),
                        item.score() != null && item.score() > 0 ? item.score() + "/10" : "sem nota",
                        item.status() != null ? item.status() : "desconhecido",
                        item.demography() != null ? item.demography() : "desconhecida"))
                .collect(Collectors.joining("\n"));

        // Animes da lista que ficaram fora da base (ex.: nota abaixo do filtro): também não devem ser recomendados
        Set<Long> baseIds = base.stream().map(UserAnimeDto::malId).collect(Collectors.toSet());
        String otherKnown = known.stream()
                .filter(item -> !baseIds.contains(item.malId()))
                .map(UserAnimeDto::name)
                .collect(Collectors.joining("; "));

        String prompt = """
                Abaixo está a minha lista de animes do MyAnimeList, com a nota que dei (de 1 a 10) e o status \
                (completed, watching, on_hold, dropped ou plan_to_watch). Entenda o meu gosto dando mais peso \
                às notas altas; animes dropados ou com nota baixa indicam o que eu não gosto, e plan_to_watch \
                indica apenas interesse.

                Me recomende %d animes que NÃO estejam na minha lista. Para cada um, informe o nome como aparece \
                no MyAnimeList, a demografia e um motivo curto, em português, explicando a relação com os animes \
                que eu gosto.

                Minha lista:
                %s
                %s""".formatted(
                RECOMMENDATION_COUNT + USER_LIST_EXTRA,
                animes,
                otherKnown.isEmpty() ? "" : "\nTambém já conheço estes, então não os recomende: " + otherKnown + "\n");

        // Com listas grandes o Gemini às vezes repete animes da lista mesmo sendo pedido que não;
        // por isso pedimos alguns a mais e descartamos aqui os que o usuário já tem.
        Set<String> knownNames = known.stream()
                .map(UserAnimeDto::name)
                .filter(Objects::nonNull)
                .map(GeminiService::normalize)
                .collect(Collectors.toSet());

        return generate(prompt)
                .map(response -> new RecommendationResponse(response.recommendations().stream()
                        .filter(rec -> rec.name() != null && !knownNames.contains(normalize(rec.name())))
                        .limit(RECOMMENDATION_COUNT)
                        .toList()));
    }

    /** Compara títulos ignorando maiúsculas, acentos e pontuação. */
    private static String normalize(String title) {
        return Normalizer.normalize(title, Normalizer.Form.NFD)
                .replaceAll("[^\\p{Alnum}]", "")
                .toLowerCase(Locale.ROOT);
    }

    private Mono<RecommendationResponse> generate(String prompt) {

        Map<String, Object> requestBody = Map.of(
                "contents", List.of(
                        Map.of(
                                "parts", List.of(
                                        Map.of("text", prompt)
                                )
                        )
                ),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "responseSchema", RESPONSE_SCHEMA
                )
        );

        return callWithFallback(requestBody, 0)
                .map(this::parseRecommendations);
    }

    private RecommendationResponse parseRecommendations(String json) {
        try {
            RecommendationResponse response = objectMapper.readValue(json, RecommendationResponse.class);
            if (response.recommendations() == null) {
                return new RecommendationResponse(List.of());
            }
            return response;
        } catch (JacksonException ex) {
            log.error("Resposta do Gemini não é um JSON válido: {}", json, ex);
            return new RecommendationResponse(List.of());
        }
    }

    private Mono<String> callWithFallback(Map<String, Object> requestBody, int index) {
        String model = models.get(index);
        boolean hasNext = index + 1 < models.size();

        return callModel(model, requestBody)
                .onErrorResume(ex -> hasNext && (isTemporary(ex) || isNotFound(ex)), ex -> {
                    log.warn("Modelo {} indisponível ({}), tentando {}",
                            model, ex.getMessage(), models.get(index + 1));
                    return callWithFallback(requestBody, index + 1);
                });
    }

    private Mono<String> callModel(String model, Map<String, Object> requestBody) {
        return webClient.post()
                .uri("/{model}:generateContent", model)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .header("x-goog-api-key", apiKey)
                .bodyValue(requestBody)
                .retrieve()
                .bodyToMono(Map.class)
                // Até 2 novas tentativas no mesmo modelo para erros temporários (503/429)
                .retryWhen(Retry.backoff(2, Duration.ofSeconds(1))
                        .filter(this::isTemporary)
                        .onRetryExhaustedThrow((spec, signal) -> signal.failure()))
                .doOnError(WebClientResponseException.class, ex ->
                        log.error("Gemini ({}) respondeu {}: {}", model,
                                ex.getStatusCode(), ex.getResponseBodyAsString()))
                .map(this::extractText);
    }

    private boolean isTemporary(Throwable ex) {
        if (ex instanceof WebClientResponseException wex) {
            HttpStatusCode status = wex.getStatusCode();
            return status.value() == HttpStatus.SERVICE_UNAVAILABLE.value()
                    || status.value() == HttpStatus.TOO_MANY_REQUESTS.value();
        }
        return false;
    }

    /** 404: modelo aposentado ou inexistente; vale tentar o próximo da lista. */
    private boolean isNotFound(Throwable ex) {
        return ex instanceof WebClientResponseException wex
                && wex.getStatusCode().value() == HttpStatus.NOT_FOUND.value();
    }

    @SuppressWarnings("unchecked")
    private String extractText(Map response) {
        var candidates = (List<Map<String, Object>>) response.get("candidates");
        if (candidates != null && !candidates.isEmpty()) {
            var content = (Map<String, Object>) candidates.get(0).get("content");
            if (content != null && !content.isEmpty()) {
                var parts = (List<Map<String, Object>>) content.get("parts");
                if (parts != null && !parts.isEmpty()) {
                    Object text = parts.get(0).get("text");
                    if (text != null) {
                        return text.toString();
                    }
                }
            }
        }
        // Nenhuma recomendação foi gerada
        return "{\"recommendations\": []}";
    }

}
