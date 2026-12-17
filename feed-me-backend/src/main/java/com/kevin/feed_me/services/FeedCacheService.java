package com.kevin.feed_me.services;

import com.kevin.feed_me.dto.TimelinePageResponse;

import java.util.Optional;

public interface FeedCacheService {
    int DEFAULT_PAGE_SIZE = 5;

    Optional<TimelinePageResponse> getHomeFeed(String userId);
    void cacheHomeFeed(TimelinePageResponse response);
}
