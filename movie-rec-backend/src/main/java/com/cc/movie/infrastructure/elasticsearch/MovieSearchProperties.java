package com.cc.movie.infrastructure.elasticsearch;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Data
@Component
@ConfigurationProperties(prefix = "movie.search")
public class MovieSearchProperties {

    private String indexName = "recommend";

    private List<String> textFields = new ArrayList<>(List.of("name^5", "directors^3", "actors^3", "descri"));

    private String genreField = "genres";
}
