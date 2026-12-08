package dev.Berg10x.AniListAI.model;

import dev.Berg10x.AniListAI.model.enums.Demography;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "anime_item")
@NoArgsConstructor
@AllArgsConstructor
public class AnimeItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Enumerated(EnumType.STRING)
    private Demography demography;

    private Integer quantityEp;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Demography getDemography() {
        return demography;
    }

    public void setDemography(Demography demography) {
        this.demography = demography;
    }

    public Integer getQuantityEp() {
        return quantityEp;
    }

    public void setQuantityEp(Integer quantityEp) {
        this.quantityEp = quantityEp;
    }
}
