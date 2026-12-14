package dev.Berg10x.AniListAI.controller;

import dev.Berg10x.AniListAI.dto.MalAnimeDto;
import dev.Berg10x.AniListAI.dto.UserAnimeDto;
import dev.Berg10x.AniListAI.service.MyAnimeListService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    /**
     * Lista de animes de um usuário do MAL, da maior para a menor nota.
     *
     * @param minScore opcional (1 a 10): devolve só os animes com nota maior ou igual; sem ele, devolve todos
     */
    @GetMapping("/users/{username}/animelist")
    public Mono<ResponseEntity<List<UserAnimeDto>>> userAnimeList(@PathVariable String username,
                                                                  @RequestParam(required = false) Integer minScore) {

        if (minScore != null && (minScore < 1 || minScore > 10)) {
            return Mono.just(ResponseEntity.badRequest().build());
        }

        return myAnimeListService.getUserAnimeList(username)
                .map(animes -> ResponseEntity.ok(MyAnimeListService.filterByMinScore(animes, minScore)));
    }

}
