package dev.Berg10x.AniListAI.service;

import dev.Berg10x.AniListAI.dto.MalAnimeDto;
import dev.Berg10x.AniListAI.dto.UserAnimeDto;
import dev.Berg10x.AniListAI.dto.mal.MalSearchResponse;
import dev.Berg10x.AniListAI.dto.mal.MalUserAnimeListResponse;
import dev.Berg10x.AniListAI.model.enums.Demography;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
public class MyAnimeListService {

    private static final Logger log = LoggerFactory.getLogger(MyAnimeListService.class);

    /** Limite máximo aceito pela API do MAL no endpoint de busca. */
    private static final int MAX_LIMIT = 100;

    /** Maior página aceita pelo MAL na lista de usuário; listas maiores são buscadas em várias páginas. */
    private static final int USER_LIST_PAGE_SIZE = 1000;

    /** Nome da demografia no MAL -> enum da aplicação. */
    private static final Map<String, Demography> DEMOGRAPHIES = Map.of(
            "shounen", Demography.SHONEN,
            "seinen", Demography.SEINEN,
            "shoujo", Demography.SHOUJO,
            "josei", Demography.JOSEI
    );

    private final WebClient malWebClient;

    @Value("${mal.api.id}")
    private String clientId;

    public MyAnimeListService(@Qualifier("malWebClient") WebClient malWebClient) {
        this.malWebClient = malWebClient;
    }

    /**
     * Busca animes pelo nome no MyAnimeList e devolve uma lista apenas com as
     * principais informações (nome, quantidade de episódios e demografia).
     *
     * @param name  texto a buscar (o MAL exige pelo menos 3 caracteres)
     * @param limit quantidade máxima de resultados (1 a 100)
     */
    public Mono<List<MalAnimeDto>> searchAnimes(String name, int limit) {

        int safeLimit = Math.max(1, Math.min(limit, MAX_LIMIT));

        return malWebClient.get()
                .uri(uri -> uri.path("/anime")
                        .queryParam("q", name)
                        .queryParam("limit", safeLimit)
                        .queryParam("fields", "num_episodes,genres")
                        .build())
                .header("X-MAL-CLIENT-ID", clientId)
                .retrieve()
                .bodyToMono(MalSearchResponse.class)
                .doOnError(WebClientResponseException.class, ex ->
                        log.error("MyAnimeList respondeu {}: {}",
                                ex.getStatusCode(), ex.getResponseBodyAsString()))
                .map(this::toAnimeItems)
                .defaultIfEmpty(List.of());
    }

    /**
     * Busca todos os animes da lista pública de um usuário do MyAnimeList,
     * percorrendo todas as páginas, ordenados da maior para a menor nota.
     * <p>
     * Inclui todos os status (assistindo, completo, pausado, dropado e planejado).
     * Use {@link #filterByMinScore} para ficar só com os mais bem avaliados.
     *
     * @param username nome do usuário no MAL
     */
    public Mono<List<UserAnimeDto>> getUserAnimeList(String username) {

        return fetchUserListPage(malWebClient.get()
                        .uri(uri -> uri.path("/users/{user}/animelist")
                                .queryParam("fields", "list_status,num_episodes,genres")
                                .queryParam("limit", USER_LIST_PAGE_SIZE)
                                .queryParam("sort", "list_score")
                                // Sem isso o MAL omite animes marcados como NSFW, e a lista viria incompleta
                                .queryParam("nsfw", true)
                                .build(username)))
                .expand(page -> page.paging() != null && page.paging().next() != null
                        ? fetchUserListPage(malWebClient.get().uri(URI.create(page.paging().next())))
                        : Mono.empty())
                .filter(page -> page.data() != null)
                .flatMapIterable(MalUserAnimeListResponse::data)
                .filter(entry -> entry.node() != null)
                .map(this::toUserAnimeDto)
                .collectSortedList(Comparator.comparing(UserAnimeDto::score).reversed());
    }

    /**
     * Mantém apenas os animes com nota maior ou igual a {@code minScore}.
     * Com {@code minScore} nulo devolve a lista inteira; animes sem nota (0) só entram nesse caso.
     */
    public static List<UserAnimeDto> filterByMinScore(List<UserAnimeDto> animes, Integer minScore) {
        if (minScore == null) {
            return animes;
        }
        return animes.stream()
                .filter(anime -> anime.score() >= minScore)
                .toList();
    }

    private Mono<MalUserAnimeListResponse> fetchUserListPage(WebClient.RequestHeadersSpec<?> request) {
        return request
                .header("X-MAL-CLIENT-ID", clientId)
                .retrieve()
                .bodyToMono(MalUserAnimeListResponse.class)
                .doOnError(WebClientResponseException.class, ex ->
                        log.error("MyAnimeList respondeu {} ao buscar lista de usuário: {}",
                                ex.getStatusCode(), ex.getResponseBodyAsString()))
                // Devolve ao cliente um status claro em vez de 500
                .onErrorMap(WebClientResponseException.NotFound.class, ex ->
                        new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuário não encontrado no MyAnimeList"))
                .onErrorMap(WebClientResponseException.Forbidden.class, ex ->
                        new ResponseStatusException(HttpStatus.FORBIDDEN, "A lista deste usuário é privada"));
    }

    private UserAnimeDto toUserAnimeDto(MalUserAnimeListResponse.Entry entry) {
        MalAnimeDto anime = toAnimeDto(entry.node());
        var listStatus = entry.listStatus();
        return new UserAnimeDto(
                anime.malId(),
                anime.name(),
                anime.quantityEp(),
                anime.demography(),
                anime.imageUrl(),
                listStatus != null ? listStatus.status() : null,
                listStatus != null && listStatus.score() != null ? listStatus.score() : 0
        );
    }

    private List<MalAnimeDto> toAnimeItems(MalSearchResponse response) {
        if (response.data() == null) {
            return List.of();
        }
        return response.data().stream()
                .map(MalSearchResponse.Data::node)
                .filter(Objects::nonNull)
                .map(this::toAnimeDto)
                .toList();
    }

    private MalAnimeDto toAnimeDto(MalSearchResponse.Node node) {
        String imageUrl = node.mainPicture() != null ? node.mainPicture().medium() : null;
        return new MalAnimeDto(
                node.id(),
                node.title(),
                // O MAL devolve 0 quando o número de episódios ainda não é conhecido (anime em lançamento)
                node.numEpisodes(),
                extractDemography(node.genres()),
                imageUrl
        );
    }

    /** Retorna a demografia encontrada nos gêneros, ou null se o anime não tiver uma. */
    private Demography extractDemography(List<MalSearchResponse.Genre> genres) {
        if (genres == null) {
            return null;
        }
        return genres.stream()
                .map(MalSearchResponse.Genre::name)
                .filter(Objects::nonNull)
                .map(genre -> DEMOGRAPHIES.get(genre.toLowerCase()))
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }
}
