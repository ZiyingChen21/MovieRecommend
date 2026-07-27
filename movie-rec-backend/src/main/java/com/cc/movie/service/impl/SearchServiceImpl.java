package com.cc.movie.service.impl;

import com.cc.movie.entity.Recommendation;
import com.cc.movie.search.MovieSearchCriteria;
import com.cc.movie.search.MovieSearchGateway;
import com.cc.movie.service.SearchService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
public class SearchServiceImpl implements SearchService {

    private final MovieSearchGateway movieSearchGateway;

    public SearchServiceImpl(MovieSearchGateway movieSearchGateway) {
        this.movieSearchGateway = movieSearchGateway;
    }

    @Override
    public List<Recommendation> searchMovies(String text, int maxItems) {
        if (text == null || text.trim().isEmpty()) {
            return List.of();
        }
        return movieSearchGateway.search(MovieSearchCriteria.text(text.trim(), maxItems));
    }

    @Override
    public List<Recommendation> searchByGenres(String genres, int maxItems) {
        return movieSearchGateway.search(MovieSearchCriteria.genre(genres, maxItems));
    }
}
