package dev.Berg10x.AniListAI.controller;

import dev.Berg10x.AniListAI.dto.RecommendationRequest;
import dev.Berg10x.AniListAI.dto.RecommendationResponse;
import dev.Berg10x.AniListAI.service.GeminiService;
import dev.Berg10x.AniListAI.service.MyAnimeListService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.List;

@RestController
@RequestMapping("/generate")
public class AniListController {

    /** Máximo de animes aceitos como base para a recomendação. */
    private static final int MAX_SELECTED = 10;

    private final GeminiService geminiService;
    private final MyAnimeListService myAnimeListService;

    public AniListController(GeminiService geminiService, MyAnimeListService myAnimeListService) {
        this.geminiService = geminiService;
        this.myAnimeListService = myAnimeListService;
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

    /**
     * Recomenda com base na lista de um usuário do MyAnimeList.
     *
     * @param minScore opcional (1 a 10): usa como base só os animes com nota maior ou igual;
     *                 sem ele, usa a lista inteira. Em ambos os casos nenhum anime da lista é recomendado.
     */
    @GetMapping("/mal/{username}")
    public Mono<ResponseEntity<RecommendationResponse>> generateFromMalUser(@PathVariable String username,
                                                                            @RequestParam(required = false) Integer minScore) {

        if (minScore != null && (minScore < 1 || minScore > 10)) {
            return Mono.just(ResponseEntity.badRequest().build());
        }

        return myAnimeListService.getUserAnimeList(username)
                .flatMap(all -> {
                    var base = MyAnimeListService.filterByMinScore(all, minScore);
                    if (base.isEmpty()) {
                        // Lista vazia, ou nenhum anime com a nota mínima pedida
                        return Mono.just(ResponseEntity.noContent().<RecommendationResponse>build());
                    }
                    return geminiService.recommendFromUserList(base, all)
                            .map(ResponseEntity::ok)
                            .defaultIfEmpty(ResponseEntity.noContent().build());
                });

    }

}
