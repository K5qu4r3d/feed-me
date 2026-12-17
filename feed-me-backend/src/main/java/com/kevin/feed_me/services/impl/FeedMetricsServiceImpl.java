package com.kevin.feed_me.services.impl;

import com.kevin.feed_me.services.FeedMetricsService;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class FeedMetricsServiceImpl implements FeedMetricsService {
    private final MeterRegistry meterRegistry;

    @Override
    public long startTimer() {
        return System.nanoTime();
    }

    @Override
    public void recordHomeFeedRequest(long startedAtNanos,
                                      String cacheOutcome,
                                      String mergeMode,
                                      boolean hasNextCursor,
                                      int itemsReturned) {
        Timer.builder("feed_me.feed.home.latency")
                .description("Home feed request latency")
                .tag("cache_outcome", cacheOutcome)
                .tag("merge_mode", mergeMode)
                .register(meterRegistry)
                .record(System.nanoTime() - startedAtNanos, TimeUnit.NANOSECONDS);

        Counter.builder("feed_me.feed.home.requests")
                .description("Home feed requests")
                .tag("cache_outcome", cacheOutcome)
                .tag("merge_mode", mergeMode)
                .register(meterRegistry)
                .increment();

        DistributionSummary.builder("feed_me.feed.home.items_returned")
                .description("Number of items returned in home feed pages")
                .baseUnit("items")
                .register(meterRegistry)
                .record(itemsReturned);

        if (hasNextCursor) {
            meterRegistry.counter("feed_me.feed.home.next_cursor").increment();
        }
    }

    @Override
    public void recordHomeFeedRequestedPageSize(int requestedLimit, int normalizedPageSize) {
        DistributionSummary.builder("feed_me.feed.home.requested_page_size")
                .description("Requested and normalized home feed page sizes")
                .baseUnit("items")
                .tag("requested_limit", String.valueOf(requestedLimit))
                .register(meterRegistry)
                .record(normalizedPageSize);
    }

    @Override
    public void recordUserFeedRequest(long startedAtNanos, boolean hasNextCursor, int itemsReturned) {
        Timer.builder("feed_me.feed.user.latency")
                .description("User feed request latency")
                .register(meterRegistry)
                .record(System.nanoTime() - startedAtNanos, TimeUnit.NANOSECONDS);

        Counter.builder("feed_me.feed.user.requests")
                .description("User feed requests")
                .register(meterRegistry)
                .increment();

        DistributionSummary.builder("feed_me.feed.user.items_returned")
                .description("Number of items returned in user feed pages")
                .baseUnit("items")
                .register(meterRegistry)
                .record(itemsReturned);

        if (hasNextCursor) {
            meterRegistry.counter("feed_me.feed.user.next_cursor").increment();
        }
    }

    @Override
    public void recordUserFeedRequestedPageSize(int requestedLimit, int normalizedPageSize) {
        DistributionSummary.builder("feed_me.feed.user.requested_page_size")
                .description("Requested and normalized user feed page sizes")
                .baseUnit("items")
                .tag("requested_limit", String.valueOf(requestedLimit))
                .register(meterRegistry)
                .record(normalizedPageSize);
    }

    @Override
    public void recordHomeFeedCacheLookup(String outcome) {
        meterRegistry
                .counter("feed_me.feed.home.cache.lookups", "outcome", outcome)
                .increment();
    }

    @Override
    public void recordHomeFeedMerge(String mode, int baseItemsUsed, int hotItemsUsed) {
        meterRegistry
                .counter("feed_me.feed.home.merge", "mode", mode)
                .increment();

        meterRegistry
                .summary("feed_me.feed.home.merge.base_items")
                .record(baseItemsUsed);

        meterRegistry
                .summary("feed_me.feed.home.merge.hot_items")
                .record(hotItemsUsed);
    }

    @Override
    public void recordFollowRequest(long startedAtNanos, String action, boolean createdRelation) {
        Timer.builder("feed_me.follows.latency")
                .description("Follow and unfollow request latency")
                .tag("action", action)
                .tag("changed_state", String.valueOf(createdRelation))
                .register(meterRegistry)
                .record(System.nanoTime() - startedAtNanos, TimeUnit.NANOSECONDS);

        Counter.builder("feed_me.follows.requests")
                .description("Follow and unfollow requests")
                .tag("action", action)
                .tag("changed_state", String.valueOf(createdRelation))
                .register(meterRegistry)
                .increment();
    }

    @Override
    public void recordServiceError(String operation, String statusCode) {
        Counter.builder("feed_me.service.errors")
                .description("Service-level errors by operation and status code")
                .tag("operation", operation)
                .tag("status", statusCode)
                .register(meterRegistry)
                .increment();
    }

    @Override
    public void recordDeliveryPath(String deliveryPath) {
        meterRegistry
                .counter("feed_me.feed.delivery.path", "path", deliveryPath)
                .increment();
    }

    @Override
    public void recordCacheMutation(String action) {
        meterRegistry.counter("feed_me.feed.cache.mutations", "action", action);
    }
}
