package dev.Berg10x.AniListAI.dto.mal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Resposta de GET /v2/anime da API do MyAnimeList.
 * Mapeia apenas os campos usados; o restante é ignorado.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MalSearchResponse(List<Data> data) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Data(Node node) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Node(
            Long id,
            String title,
            @JsonProperty("main_picture") Picture mainPicture,
            @JsonProperty("num_episodes") Integer numEpisodes,
            List<Genre> genres
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Picture(String medium, String large) {
    }

    /** No MAL a demografia (Shounen, Seinen, ...) vem dentro da lista de gêneros. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Genre(Long id, String name) {
    }
}
