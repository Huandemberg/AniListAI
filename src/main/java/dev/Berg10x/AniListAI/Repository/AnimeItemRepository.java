package dev.Berg10x.AniListAI.Repository;

import dev.Berg10x.AniListAI.model.AnimeItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AnimeItemRepository extends JpaRepository<AnimeItem, Long> {
}
