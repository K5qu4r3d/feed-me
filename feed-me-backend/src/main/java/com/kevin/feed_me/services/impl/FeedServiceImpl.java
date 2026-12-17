package com.kevin.feed_me.services.impl;

import com.kevin.feed_me.dto.FeedItemResponse;
import com.kevin.feed_me.dto.TimelineMode;
import com.kevin.feed_me.dto.TimelinePageResponse;
import com.kevin.feed_me.dto.UserResponse;
import com.kevin.feed_me.mapper.UserMapper;
import com.kevin.feed_me.model.Relation;
import com.kevin.feed_me.model.Post;
import com.kevin.feed_me.model.User;
import com.kevin.feed_me.repository.RelationRepository;
import com.kevin.feed_me.repository.PostRepository;
import com.kevin.feed_me.repository.UserRepository;
import com.kevin.feed_me.services.*;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class FeedServiceImpl implements FeedService {
    private static final Comparator<FeedItemResponse> FEED_ORDER = Comparator
            .comparing(FeedItemResponse::createdAt)
            .thenComparing(FeedItemResponse::postId)
            .reversed();

    private final FeedMetricsService feedMetricsService;
    private final FeedCacheService feedCacheService;
    private final UserRepository userRepository;
    private final RelationRepository relationRepository;
    private final PostRepository postRepository;
    private final UserMapper userMapper;

    @Override
    public TimelinePageResponse getHomeFeed(String userId, String cursor, int limit) {
        long startedAtNanos = feedMetricsService.startTimer();
        int pageSize = normalizeLimit(limit);

        feedMetricsService.recordHomeFeedRequestedPageSize(limit, pageSize);

        try {
            User viewer = getUser(userId);
            String viewerId = viewer.getId();
            VisibleAuthors visibleAuthors = getVisibleAuthors(viewer);
            Set<String> hotAuthorIds = visibleAuthors.hotAuthorIds();
            Set<String> nonHotAuthorIds = visibleAuthors.nonHotAuthorIds();
            Set<String> allAuthorIds = visibleAuthors.allAuthorIds();

            FeedCursorCodec.FeedCursor pageCursor = FeedCursorCodec.parse(cursor);
            NormalFeedSliceResult nfsr = getNormalHomeFeedSlice(viewerId, nonHotAuthorIds, pageCursor, pageSize);
            FeedSlice normalSlice = nfsr.slice();
            FeedSlice hotSlice = getHotHomeFeedSlice(viewerId, hotAuthorIds, pageCursor, pageSize);
            int totalItems = Math.toIntExact(postRepository.countByAuthor_IdIn(allAuthorIds));

            // Merge normal and hot home feed slices
            TimelinePageResponse response = mergeHomeFeedSlices(userId, totalItems, pageSize, normalSlice, hotSlice);

            String cacheOutcome = nfsr.cacheOutcome();
            String mergeMode = determineMergeMode(normalSlice, hotSlice);

            if (response == null) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
            }

            boolean hasNextCursor = response.nextCursor() != null;
            int itemsReturned = response.items().size();

            feedMetricsService.recordHomeFeedRequest(
                    startedAtNanos,
                    cacheOutcome,
                    mergeMode,
                    hasNextCursor,
                    itemsReturned
            );

            return response;
        } catch (ResponseStatusException e) {
            feedMetricsService.recordServiceError(
                    "get_home_feed",
                    e.getStatusCode().toString()
            );

            throw e;
        }
    }

    @Override
    public TimelinePageResponse getUserFeed(String userId, String cursor, int limit) {
        long startedAtNanos = feedMetricsService.startTimer();
        int pageSize = normalizeLimit(limit);

        feedMetricsService.recordUserFeedRequestedPageSize(limit, pageSize);

        try {
            getUser(userId);

            FeedCursorCodec.FeedCursor pageCursor = FeedCursorCodec.parse(cursor);

            int fetchSize = pageSize + 1;
            List<Post> posts = fetchUserFeedPosts(userId, pageCursor, fetchSize);
            int totalItems = Math.toIntExact(postRepository.countByAuthor_Id(userId));
            TimelinePageResponse response = buildTimelinePage(userId, TimelineMode.USER, posts, totalItems, pageSize);

            boolean hasNextCursor = response.nextCursor() != null;
            int itemsReturned = response.items().size();
            feedMetricsService.recordUserFeedRequest(startedAtNanos, hasNextCursor, itemsReturned);

            return response;
        } catch (ResponseStatusException e) {
            feedMetricsService.recordServiceError("get_user_feed", e.getStatusCode().toString());
            throw e;
        }
    }

    @Override
    public List<UserResponse> getUsers() {
        return userRepository.findAll(Sort.by("id")).stream()
                .map(userMapper::toUserResponse)
                .toList();
    }

    private TimelinePageResponse buildTimelinePage(String timelineOwnerId,
                                                   TimelineMode mode,
                                                   List<Post> posts,
                                                   int totalItems,
                                                   int pageSize) {
        boolean hasMore = posts.size() > pageSize;
        List<Post> pagePosts = hasMore ? posts.subList(0, pageSize) : posts;

        List<FeedItemResponse> pageItems = pagePosts.stream()
                .map(post -> toFeedItem(post, timelineOwnerId, Set.of(timelineOwnerId)))
                .toList();

        String nextCursor = hasMore && !pageItems.isEmpty()
                ? FeedCursorCodec.encode(pageItems.getLast())
                : null;

        return new TimelinePageResponse(timelineOwnerId, mode, totalItems, pageItems, nextCursor);
    }

    private List<Post> fetchUserFeedPosts(String userId, FeedCursorCodec.FeedCursor cursor, int fetchSize) {
        PageRequest request = PageRequest.of(0, fetchSize);

        if (cursor == null) {
            return postRepository.findByAuthor_IdOrderByCreatedAtDescIdDesc(userId, request);
        }

        Instant createdAt = cursor.createdAt();
        String postId = cursor.postId();
        return postRepository.findUserFeedPageAfterCursor(userId, createdAt, postId, request);
    }

    private TimelinePageResponse mergeHomeFeedSlices(String userId,
                                                     int totalItems,
                                                     int pageSize,
                                                     FeedSlice normalSlice,
                                                     FeedSlice hotSlice) {
        List<FeedItemResponse> mergedItems = new ArrayList<>(pageSize + 1);
        int normalIndex = 0, hotIndex = 0, normalItemsUsed = 0, hotItemsUsed = 0;

        while (mergedItems.size() < pageSize + 1
                && (normalIndex < normalSlice.items().size() || hotIndex < hotSlice.items().size())) {
            FeedItemResponse nextNormal = normalIndex < normalSlice.items().size()
                    ? normalSlice.items().get(normalIndex)
                    : null;

            FeedItemResponse nextHot = hotIndex < hotSlice.items().size()
                    ? hotSlice.items().get(hotIndex)
                    : null;

            if (nextHot == null || (nextNormal != null && FEED_ORDER.compare(nextNormal, nextHot) <= 0)) {
                mergedItems.add(nextNormal);
                normalIndex++;
                normalItemsUsed++;
            } else {
                mergedItems.add(nextHot);
                hotIndex++;
                hotItemsUsed++;
            }
        }

        boolean hasMore = mergedItems.size() > pageSize
                || normalIndex < normalSlice.items().size()
                || hotIndex < hotSlice.items().size()
                || normalSlice.hasMore()
                || hotSlice.hasMore();

        List<FeedItemResponse> pageItems = mergedItems.size() > pageSize
                ? mergedItems.subList(0, pageSize)
                : mergedItems;

        String nextCursor = hasMore && !pageItems.isEmpty()
                ? FeedCursorCodec.encode(pageItems.getLast())
                : null;

        feedMetricsService.recordHomeFeedMerge(
                determineMergeMode(normalSlice, hotSlice),
                normalItemsUsed,
                hotItemsUsed
        );

        return new TimelinePageResponse(userId, TimelineMode.HOME, totalItems, pageItems, nextCursor);
    }

    private String determineMergeMode(FeedSlice normalSlice, FeedSlice hotSlice) {
        boolean hasNormal = !normalSlice.items().isEmpty();
        boolean hasHot = !hotSlice.items().isEmpty();

        if (hasNormal && hasHot) {
            return "mixed";
        }

        if (hasNormal) {
            return "normal_only";
        }

        if (hasHot) {
            return "hot_only";
        }

        return "empty";
    }

    private FeedSlice getHotHomeFeedSlice(String userId,
                                          Set<String> hotAuthorIds,
                                          FeedCursorCodec.FeedCursor cursor,
                                          int pageSize) {
        if (hotAuthorIds.isEmpty()) {
            return new FeedSlice(List.of(), false);
        }

        List<Post> posts = fetchHomeFeedPosts(hotAuthorIds, cursor, pageSize + 1);

        return buildFeedSlice(posts, pageSize, userId, hotAuthorIds);
    }

    private NormalFeedSliceResult getNormalHomeFeedSlice(String userId,
                                                         Set<String> nonHotAuthorIds,
                                                         FeedCursorCodec.FeedCursor cursor,
                                                         int pageSize) {
        if (nonHotAuthorIds.isEmpty()) {
            FeedSlice slice = new FeedSlice(List.of(), false);
            return new NormalFeedSliceResult(slice, "empty_non_hot");
        }

        Optional<FeedSlice> cachedSlice = getCachedNormalHomeFeedSlice(userId, cursor, pageSize);

        if (cachedSlice.isPresent()) {
            return new NormalFeedSliceResult(cachedSlice.get(), "hit");
        }

        List<Post> posts = fetchHomeFeedPosts(nonHotAuthorIds, cursor, pageSize + 1);
        FeedSlice slice = buildFeedSlice(posts, pageSize, userId, nonHotAuthorIds);

        // Verify whether home feed was cached
        if (cursor == null && pageSize == FeedCacheService.DEFAULT_PAGE_SIZE) {
            String nextCursor = slice.hasMore() && !slice.items.isEmpty()
                    ? FeedCursorCodec.encode(slice.items().get(slice.items.size() - 1))
                    : null;
            TimelinePageResponse response = new TimelinePageResponse(
                    userId,
                    TimelineMode.HOME,
                    Math.toIntExact(postRepository.countByAuthor_IdIn(nonHotAuthorIds)),
                    slice.items,
                    nextCursor
            );

            feedCacheService.cacheHomeFeed(response);
        }

        return new NormalFeedSliceResult(slice, "miss");
    }

    private FeedSlice buildFeedSlice(List<Post> posts,
                                     int pageSize,
                                     String userId,
                                     Set<String> visibleAuthorIds) {
        boolean hasMore = posts.size() > pageSize;
        List<Post> pagePosts = hasMore ? posts.subList(0, pageSize) : posts;
        List<FeedItemResponse> pageItems = pagePosts.stream()
                .map(post -> toFeedItem(post, userId, visibleAuthorIds))
                .toList();

        return new FeedSlice(pageItems, hasMore);
    }

    private FeedItemResponse toFeedItem(Post post, String viewerId, Set<String> visibleAuthorIds) {
        User author = post.getAuthor();
        double freshnessWindow = 600.0;
        double recencyScore = 1.0 - Duration.between(post.getCreatedAt(), Instant.now()).toMinutes() / freshnessWindow;
        double hotUserPenalty = author.isHotUser() ? 0.15 : 0.0;
        double affinityBoost = visibleAuthorIds.contains(author.getId()) && viewerId.equals(author.getId()) ? 0.0 : 0.2;

        // Get ranking score within 0.0 and 1.0, rounded to 2 decimals
        double rankingScore = Math.round(((recencyScore + affinityBoost) - hotUserPenalty) * 100.0) / 100.0;

        String deliveryStrategy = author.isHotUser() ? "hybrid-pull" : "fan-out-on-write";

        String rankingReason = author.isHotUser()
                ? "Hot-user content is blended with a pull-based bias to reduce write amplifications"
                : "Recent content from followed accounts is promoted for freshness and affinity";

        return new FeedItemResponse(
                post.getId(),
                author.getId(),
                author.getHandle(),
                author.getName(),
                post.getContent(),
                post.getCreatedAt(),
                rankingScore,
                deliveryStrategy,
                rankingReason
        );
    }

    private List<Post> fetchHomeFeedPosts(Set<String> authorIds,
                                          FeedCursorCodec.FeedCursor cursor,
                                          int fetchSize) {
        PageRequest request = PageRequest.of(0, fetchSize);

        if (cursor == null) {
            return postRepository.findByAuthor_IdInOrderByCreatedAtDescIdDesc(authorIds, request);
        }

        return postRepository.findHomeFeedPageAfterCursor(
                authorIds, cursor.createdAt(), cursor.postId(), request
        );
    }

    private Optional<FeedSlice> getCachedNormalHomeFeedSlice(String userId,
                                                             FeedCursorCodec.FeedCursor cursor,
                                                             int pageSize) {
        if (cursor == null) {
            feedMetricsService.recordHomeFeedCacheLookup("bypass_cursor");
            return Optional.empty();
        }

        if (pageSize > FeedCacheService.DEFAULT_PAGE_SIZE) {
            feedMetricsService.recordHomeFeedCacheLookup("bypass_page_size");
            return Optional.empty();
        }

        Optional<TimelinePageResponse> cachedPage = feedCacheService.getHomeFeed(userId);

        if (cachedPage.isEmpty()) {
            feedMetricsService.recordHomeFeedCacheLookup("miss");
            return Optional.empty();
        }

        Optional<FeedSlice> adapted = adaptCachedFirstPage(cachedPage.get(), pageSize);
        feedMetricsService.recordHomeFeedCacheLookup(adapted.isPresent() ? "hit" : "incomplete");
        return adapted;
    }

    private Optional<FeedSlice> adaptCachedFirstPage(TimelinePageResponse cachedPage, int pageSize) {
        if (cachedPage.items().size() < pageSize && cachedPage.nextCursor() != null) {
            // User has asked for more items than the cache size (and there is more), so return nothing
            return Optional.empty();
        }

        List<FeedItemResponse> pageItems = cachedPage.items().stream().limit(pageSize).toList();
        FeedSlice slice = new FeedSlice(pageItems, cachedPage.totalItems() > pageItems.size());
        return Optional.of(slice);
    }

    private VisibleAuthors getVisibleAuthors(User viewer) {
        List<Relation> relations = relationRepository.findByFollower_Id(viewer.getId());

        Set<String> allAuthorIds = new LinkedHashSet<>();
        Set<String> hotAuthorIds = new LinkedHashSet<>();
        Set<String> nonHotAuthorIds = new LinkedHashSet<>();

        allAuthorIds.add(viewer.getId());

        if (viewer.isHotUser()) {
            hotAuthorIds.add(viewer.getId());
        } else {
            nonHotAuthorIds.add(viewer.getId());
        }

        for (Relation relation : relations) {
            User author = relation.getTargetUser();

            allAuthorIds.add(author.getId());

            if (author.isHotUser()) {
                hotAuthorIds.add(author.getId());
            } else {
                nonHotAuthorIds.add(author.getId());
            }
        }

        return new VisibleAuthors(allAuthorIds, hotAuthorIds, nonHotAuthorIds);
    }

    private User getUser(String userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
    }

    private int normalizeLimit(int limit) {
        return limit <= 0 ? FeedCacheService.DEFAULT_PAGE_SIZE : Math.min(limit, 20);
    }

    private record VisibleAuthors(Set<String> allAuthorIds, Set<String> hotAuthorIds, Set<String> nonHotAuthorIds) {}

    private record FeedSlice(List<FeedItemResponse> items, boolean hasMore) {}

    private record NormalFeedSliceResult(FeedSlice slice, String cacheOutcome) {}
}
