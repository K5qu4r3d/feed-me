package com.kevin.feed_me.services;

import com.kevin.feed_me.dto.TimelinePageResponse;

public interface FeedService {
    TimelinePageResponse getHomeFeed(String userId, String cursor, int limit);
    TimelinePageResponse getUserFeed(String userId, String cursor, int limit);
}
