error id: file:///D:/gitClone/MovieRecommend/movie-rec-backend/src/main/java/com/cc/movie/service/impl/SearchServiceImpl.java:_empty_/MovieSearchCriteria#
file:///D:/gitClone/MovieRecommend/movie-rec-backend/src/main/java/com/cc/movie/service/impl/SearchServiceImpl.java
empty definition using pc, found symbol in pc: _empty_/MovieSearchCriteria#
empty definition using semanticdb
empty definition using fallback
non-local guesses:

offset: 746
uri: file:///D:/gitClone/MovieRecommend/movie-rec-backend/src/main/java/com/cc/movie/service/impl/SearchServiceImpl.java
text:
```scala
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
        return movieSearchGateway.search(MovieSe@@archCriteria.text(text, maxItems));
    }

    @Override
    public List<Recommendation> searchByGenres(String genres, int maxItems) {
        return movieSearchGateway.search(MovieSearchCriteria.genre(genres, maxItems));
    }
}

```


#### Short summary: 

empty definition using pc, found symbol in pc: _empty_/MovieSearchCriteria#