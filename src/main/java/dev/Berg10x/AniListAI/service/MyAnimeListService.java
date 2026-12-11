package dev.Berg10x.AniListAI.service;

import dev.Berg10x.AniListAI.dto.MalAnimeDto;
import dev.Berg10x.AniListAI.dto.mal.MalSearchResponse;
import dev.Berg10x.AniListAI.model.enums.Demography;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class MyAnimeListService {

    private static final Logger log = LoggerFactory.getLogger(MyAnimeListService.class);

    /** Limite máximo aceito pela API do MAL no endpoint de busca. */
    private static final int MAX_LIMIT = 100;

    /** Nome da demografia no MAL -> enum da aplicação. */
    private static final Map<String, Demography> DEMOGRAPHIES = Map.of(
            "shounen", Demography.SHONEN,
            "seinen", Demography.SEINEN,
            "shoujo", Demography.SHOUJO,
            "josei", Demography.JOSEI
    );

    private final WebClient malWebClient;

    @Value("${mal.api.id}")
    private String clientId;

    public MyAnimeListService(@Qualifier("malWebClient") WebClient malWebClient) {
        this.malWebClient = malWebClient;
    }

    /**
     * Busca animes pelo nome no MyAnimeList e devolve uma lista apenas com as
     * principais informações (nome, quantidade de episódios e demografia).
     *
     * @param name  texto a buscar (o MAL exige pelo menos 3 caracteres)
     * @param limit quantidade máxima de resultados (1 a 100)
     */
    public Mono<List<MalAnimeDto>> searchAnimes(String name, int limit) {

        int safeLimit = Math.max(1, Math.min(limit, MAX_LIMIT));

        return malWebClient.get()
                .uri(uri -> uri.path("/anime")
                        .queryParam("q", name)
                        .queryParam("limit", safeLimit)
                        .queryParam("fields", "num_episodes,genres")
                        .build())
                .header("X-MAL-CLIENT-ID", clientId)
                .retrieve()
                .bodyToMono(MalSearchResponse.class)
                .doOnError(WebClientResponseException.class, ex ->
                        log.error("MyAnimeList respondeu {}: {}",
                                ex.getStatusCode(), ex.getResponseBodyAsString()))
                .map(this::toAnimeItems)
                .defaultIfEmpty(List.of());
    }

    private List<MalAnimeDto> toAnimeItems(MalSearchResponse response) {
        if (response.data() == null) {
            return List.of();
        }
        return response.data().stream()
                .map(MalSearchResponse.Data::node)
                .filter(Objects::nonNull)
                .map(this::toAnimeDto)
                .toList();
    }

    private MalAnimeDto toAnimeDto(MalSearchResponse.Node node) {
        String imageUrl = node.mainPicture() != null ? node.mainPicture().medium() : null;
        return new MalAnimeDto(
                node.id(),
                node.title(),
                // O MAL devolve 0 quando o número de episódios ainda não é conhecido (anime em lançamento)
                node.numEpisodes(),
                extractDemography(node.genres()),
                imageUrl
        );
    }

    /** Retorna a demografia encontrada nos gêneros, ou null se o anime não tiver uma. */
    private Demography extractDemography(List<MalSearchResponse.Genre> genres) {
        if (genres == null) {
            return null;
        }
        return genres.stream()
                .map(MalSearchResponse.Genre::name)
                .filter(Objects::nonNull)
                .map(genre -> DEMOGRAPHIES.get(genre.toLowerCase()))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }
}
