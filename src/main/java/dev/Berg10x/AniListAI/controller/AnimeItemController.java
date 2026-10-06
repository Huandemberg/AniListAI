package dev.Berg10x.AniListAI.controller;

import dev.Berg10x.AniListAI.model.AnimeItem;
import dev.Berg10x.AniListAI.service.AnimeItemService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/ani")
public class AnimeItemController {

    private final AnimeItemService animeItemService;

    public AnimeItemController(AnimeItemService animeItemService) {
        this.animeItemService = animeItemService;
    }

    @PostMapping
    public ResponseEntity<AnimeItem> create(@RequestBody AnimeItem animeItem) {

        AnimeItem aniItem = animeItemService.create(animeItem);

        return ResponseEntity.ok(aniItem);

    }

    @PutMapping("/{id}")
    public ResponseEntity<AnimeItem> update(@RequestBody AnimeItem animeItem, @PathVariable Long id){

        AnimeItem newAniItem = animeItemService.update(animeItem, id);

        return ResponseEntity.ok(newAniItem);
    }

    @GetMapping("{id}")
    public ResponseEntity<AnimeItem> findById(@PathVariable Long id){

        AnimeItem animeItem = animeItemService.findById(id);

        return ResponseEntity.ok(animeItem);

    }

    @GetMapping
    public ResponseEntity<List<AnimeItem>> findAll(){

        List<AnimeItem> listAll = animeItemService.list();
        return ResponseEntity.ok(listAll);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id){

        animeItemService.delete(id);

        return ResponseEntity.noContent().build();

    }


}
