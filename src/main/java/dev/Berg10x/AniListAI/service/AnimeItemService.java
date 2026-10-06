package dev.Berg10x.AniListAI.service;

import dev.Berg10x.AniListAI.Repository.AnimeItemRepository;
import dev.Berg10x.AniListAI.model.AnimeItem;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AnimeItemService {

    private final AnimeItemRepository animeItemRepository;

    public AnimeItemService(AnimeItemRepository animeItemRepository) {
        this.animeItemRepository = animeItemRepository;
    }

    public AnimeItem create(AnimeItem animeItem){

        return animeItemRepository.save(animeItem);
    }

    public List<AnimeItem> list(){
        return animeItemRepository.findAll();
    }

    public AnimeItem findById(Long id){

        return animeItemRepository.findById(id).orElseThrow();

    }

    public AnimeItem update(AnimeItem animeItem, Long id){

        AnimeItem newAni = this.findById(id);
        newAni.setName(animeItem.getName());
        newAni.setDemography(animeItem.getDemography());
        newAni.setQuantityEp(animeItem.getQuantityEp());

        return animeItemRepository.save(newAni);
    }

    public Void delete(Long id){

        this.findById(id);
        animeItemRepository.deleteById(id);
        return null;

    }

}
