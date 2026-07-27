package com.cc.movie.search;

import com.cc.movie.entity.Recommendation;

import java.util.List;

public interface MovieSearchGateway {

    List<Recommendation> search(MovieSearchCriteria criteria);

    void appendGenreTag(Integer mid, String tagName);
}
