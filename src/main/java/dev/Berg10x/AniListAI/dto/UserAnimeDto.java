package dev.Berg10x.AniListAI.dto;

import dev.Berg10x.AniListAI.model.enums.Demography;

/**
 * Anime da lista de um usuário do MyAnimeList.
 *
 * @param status watching, completed, on_hold, dropped ou plan_to_watch
 * @param score  nota do usuário de 1 a 10; 0 quando não avaliado
 */
public record UserAnimeDto(
        Long malId,
        String name,
        Integer quantityEp,
        Demography demography,
        String imageUrl,
        String status,
        Integer score
) {
}
