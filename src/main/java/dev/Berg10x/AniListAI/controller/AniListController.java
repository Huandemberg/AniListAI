package dev.Berg10x.AniListAI.controller;

import dev.Berg10x.AniListAI.model.AnimeItem;
import dev.Berg10x.AniListAI.service.AnimeItemService;
import dev.Berg10x.AniListAI.service.GeminiService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.List;

@RestController
@RequestMapping("/generate")
public class AniListController {

    private final AnimeItemService service;
    private final GeminiService geminiService;

    public AniListController(AnimeItemService service, GeminiService geminiService) {
        this.service = service;
        this.geminiService = geminiService;
    }

    @GetMapping
    public Mono<ResponseEntity<String>> generatAniList(){

        List<AnimeItem> animeItems = service.list();
        return geminiService.gererateAniList(animeItems)
                .map(ResponseEntity::ok)
                .defaultIfEmpty(ResponseEntity.noContent().build());

    }

}
