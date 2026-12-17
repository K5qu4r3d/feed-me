package com.kevin.feed_me.services;

public interface FeedMetricsService {
    long startTimer();

    void recordHomeFeedRequest(long startedAtNanos,
                               String cacheOutcome,
                               String mergeMode,
                               boolean hasNextCursor,
                               int itemsReturned);

    void recordHomeFeedRequestedPageSize(int requestedLimit,
                                         int normalizedPageSize);

    void recordUserFeedRequest(long startedAtNanos,
                               boolean hasNextCursor,
                               int itemsReturned);

    void recordUserFeedRequestedPageSize(int requestedLimit,
                                         int normalizedPageSize);

    void recordHomeFeedCacheLookup(String outcome);

    void recordHomeFeedMerge(String mode, int baseItemsUsed, int hotItemsUsed);

    void recordFollowRequest(long startedAtNanos, String action, boolean createdRelation);

    void recordServiceError(String operation, String statusCode);

    void recordDeliveryPath(String deliveryPath);

    void recordCacheMutation(String action);
}
