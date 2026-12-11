package dev.Berg10x.AniListAI.controller;

import dev.Berg10x.AniListAI.dto.MalAnimeDto;
import dev.Berg10x.AniListAI.service.MyAnimeListService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.List;

@RestController
@RequestMapping("/mal")
public class MyAnimeListController {

    private final MyAnimeListService myAnimeListService;

    public MyAnimeListController(MyAnimeListService myAnimeListService) {
        this.myAnimeListService = myAnimeListService;
    }

    @GetMapping("/search")
    public Mono<ResponseEntity<List<MalAnimeDto>>> search(@RequestParam String name,
                                                        @RequestParam(defaultValue = "10") int limit) {

        return myAnimeListService.searchAnimes(name, limit)
                .map(ResponseEntity::ok);
    }

}
