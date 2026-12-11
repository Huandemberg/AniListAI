package dev.Berg10x.AniListAI.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import dev.Berg10x.AniListAI.model.enums.Demography;

import java.util.List;

/** Recomendações geradas pelo Gemini, já estruturadas. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RecommendationResponse(List<Recommendation> recommendations) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Recommendation(String name, Demography demography, String reason) {
    }
}
