package com.cc.movie.search;

public record MovieSearchCriteria(Type type, String keyword, int limit) {

    public enum Type {
        TEXT,
        GENRE
    }

    public static MovieSearchCriteria text(String keyword, int limit) {
        return new MovieSearchCriteria(Type.TEXT, keyword, normalizeLimit(limit));
    }

    public static MovieSearchCriteria genre(String keyword, int limit) {
        return new MovieSearchCriteria(Type.GENRE, keyword, normalizeLimit(limit));
    }

    private static int normalizeLimit(int limit) {
        return limit > 0 ? limit : 20;
    }
}
