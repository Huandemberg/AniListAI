package dev.Berg10x.AniListAI.controller;

import dev.Berg10x.AniListAI.dto.RecommendationRequest;
import dev.Berg10x.AniListAI.dto.RecommendationResponse;
import dev.Berg10x.AniListAI.model.AnimeItem;
import dev.Berg10x.AniListAI.service.AnimeItemService;
import dev.Berg10x.AniListAI.service.GeminiService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.List;

@RestController
@RequestMapping("/generate")
public class AniListController {

    /** Máximo de animes aceitos como base para a recomendação. */
    private static final int MAX_SELECTED = 10;

    private final AnimeItemService service;
    private final GeminiService geminiService;

    public AniListController(AnimeItemService service, GeminiService geminiService) {
        this.service = service;
        this.geminiService = geminiService;
    }

    /** Recomenda com base nos animes salvos no banco. */
    @GetMapping
    public Mono<ResponseEntity<RecommendationResponse>> generatAniList(){

        List<AnimeItem> animeItems = service.list();
        return geminiService.gererateAniList(animeItems)
                .map(ResponseEntity::ok)
                .defaultIfEmpty(ResponseEntity.noContent().build());

    }

    /** Recomenda com base nos animes escolhidos pelo usuário (ex.: 4 animes vindos da busca do MAL). */
    @PostMapping
    public Mono<ResponseEntity<RecommendationResponse>> generateFromSelection(@RequestBody RecommendationRequest request){

        List<RecommendationRequest.SelectedAnime> animes = request.animes() == null ? List.of() :
                request.animes().stream()
                        .filter(anime -> anime != null && anime.name() != null && !anime.name().isBlank())
                        .toList();

        if (animes.isEmpty() || animes.size() > MAX_SELECTED) {
            return Mono.just(ResponseEntity.badRequest().build());
        }

        return geminiService.recommend(animes)
                .map(ResponseEntity::ok)
                .defaultIfEmpty(ResponseEntity.noContent().build());

    }

}
