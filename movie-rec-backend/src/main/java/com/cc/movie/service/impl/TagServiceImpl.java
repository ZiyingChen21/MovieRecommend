package com.cc.movie.service.impl;

import com.cc.movie.entity.Tags;
import com.cc.movie.repository.TagRepository;
import com.cc.movie.search.MovieSearchGateway;
import com.cc.movie.service.TagService;
import com.cc.movie.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
public class TagServiceImpl implements TagService {

    private final TagRepository tagRepository;

    private final MovieSearchGateway movieSearchGateway;

    public TagServiceImpl(TagRepository tagRepository, MovieSearchGateway movieSearchGateway) {
        this.tagRepository = tagRepository;
        this.movieSearchGateway = movieSearchGateway;
    }

    @Override
    public void addTagToMovie(Integer mid, String tagName) {
        Integer uid = UserHolder.getUid();

        List<Tags> existingTags = tagRepository.findByUidAndMid(uid, mid);
        if (existingTags.stream().anyMatch(t -> t.getTag().equals(tagName))) {
            log.info("User {} already tagged movie {} with [{}], skip duplicate", uid, mid, tagName);
            return;
        }

        Tags tag = new Tags();
        tag.setUid(uid);
        tag.setMid(mid);
        tag.setTag(tagName);
        tag.setTimestamp(System.currentTimeMillis() / 1000);

        tagRepository.save(tag);

        syncTagToEs(mid, tagName);
    }

    private void syncTagToEs(Integer mid, String newTag) {
        try {
            movieSearchGateway.appendGenreTag(mid, newTag);
            log.info("Synced user tag to Elasticsearch: movie [{}], tag [{}]", mid, newTag);
        } catch (Exception e) {
            log.error("Elasticsearch tag sync failed, database write is kept: {}", e.getMessage());
        }
    }

    @Override
    public List<Tags> findMovieTags(Integer mid) {
        return tagRepository.findByMid(mid);
    }

    @Override
    public List<Tags> findMyMovieTags(Integer mid) {
        Integer uid = UserHolder.getUid();
        return tagRepository.findByUidAndMid(uid, mid);
    }

    @Override
    public void removeByUidAndMidAndTag(Integer mid, String tag) {
        Integer uid = UserHolder.getUid();
        tagRepository.deleteByUidAndMidAndTag(uid, mid, tag);
        log.info("User {} removed tag {} from movie {}", uid, tag, mid);
    }
}
