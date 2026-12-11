package dev.Berg10x.AniListAI.dto;

import dev.Berg10x.AniListAI.model.enums.Demography;

/** Anime encontrado na busca do MyAnimeList, só com as informações principais. */
public record MalAnimeDto(
        Long malId,
        String name,
        Integer quantityEp,
        Demography demography,
        String imageUrl
) {
}
