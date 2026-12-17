package com.kevin.feed_me.services.impl;

import com.kevin.feed_me.dto.TimelinePageResponse;
import com.kevin.feed_me.services.FeedCacheService;
import com.kevin.feed_me.services.FeedMetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class FeedCacheServiceImpl implements FeedCacheService {
    private static final Duration HOME_FEED_TTL = Duration.ofMinutes(5);

    private final StringRedisTemplate redisTemplate;
    private final FeedMetricsService feedMetricsService;
    private final ObjectMapper objectMapper;

    @Override
    public Optional<TimelinePageResponse> getHomeFeed(String userId) {
        try {
            String payload = redisTemplate.opsForValue().get(homeFeedKey(userId));

            if (payload == null) {
                return Optional.empty();
            }

            return Optional.of(objectMapper.readValue(payload, TimelinePageResponse.class));
        } catch (Exception e) {
            log.info("Something wrong with Redis while fetching for user ID {}, {}",
                    userId,
                    e.getMessage());
            return Optional.empty();
        }
    }

    private String homeFeedKey(String userId) {
        return "feed:home:" + userId;
    }

    @Override
    public void cacheHomeFeed(TimelinePageResponse response) {
        writeHomeFeed(response);
        feedMetricsService.recordCacheMutation("write_first_page");
    }

    private void writeHomeFeed(TimelinePageResponse response) {
        try {
            String payload = objectMapper.writeValueAsString(response);
            redisTemplate.opsForValue()
                    .set(homeFeedKey(response.timelineOwnerId()), payload, HOME_FEED_TTL);
        } catch (Exception e) {
            log.info("Something wrong with Redis while fetching for user ID {}, {}",
                    response.timelineOwnerId(),
                    e.getMessage());
        }
    }
}