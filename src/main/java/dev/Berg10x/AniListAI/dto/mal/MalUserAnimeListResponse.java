package dev.Berg10x.AniListAI.dto.mal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Resposta de GET /v2/users/{user_name}/animelist da API do MyAnimeList.
 * Cada item traz o anime ({@code node}) e como ele está na lista do usuário ({@code list_status}).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record MalUserAnimeListResponse(List<Entry> data, Paging paging) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Entry(
            MalSearchResponse.Node node,
            @JsonProperty("list_status") ListStatus listStatus
    ) {
    }

    /**
     * @param status watching, completed, on_hold, dropped ou plan_to_watch
     * @param score  nota de 1 a 10; 0 quando o usuário não deu nota
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ListStatus(
            String status,
            Integer score,
            @JsonProperty("num_episodes_watched") Integer numEpisodesWatched
    ) {
    }

    /** {@code next} é a URL completa da próxima página, ou null na última. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Paging(String next) {
    }
}
