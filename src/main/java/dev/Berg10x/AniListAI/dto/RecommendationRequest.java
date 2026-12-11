package dev.Berg10x.AniListAI.dto;

import dev.Berg10x.AniListAI.model.enums.Demography;

import java.util.List;

/** Animes escolhidos pelo usuário que servem de base para a recomendação. */
public record RecommendationRequest(List<SelectedAnime> animes) {

    public record SelectedAnime(String name, Integer quantityEp, Demography demography) {
    }
}
