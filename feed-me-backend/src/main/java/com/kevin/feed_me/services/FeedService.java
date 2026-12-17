package com.kevin.feed_me.services;

import com.kevin.feed_me.dto.TimelinePageResponse;
import com.kevin.feed_me.dto.UserResponse;

import java.util.List;

public interface FeedService {
    TimelinePageResponse getHomeFeed(String userId, String cursor, int limit);
    TimelinePageResponse getUserFeed(String userId, String cursor, int limit);
    List<UserResponse> getUsers();
}
