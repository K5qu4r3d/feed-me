package com.kevin.feed_me.model;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "follow_relations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FollowRelation {
    @EmbeddedId
    private FollowRelationId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("followerId")
    @JoinColumn(name = "follower_id", nullable = false)
    private User follower;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("targetUserId")
    @JoinColumn(name = "target_user_id", nullable = false)
    private User targetUser;

    public FollowRelation(FollowRelationId id, User follower, User targetUser) {
        this.id = new FollowRelationId(follower.getId(), targetUser.getId());
        this.follower = follower;
        this.targetUser = targetUser;
    }
}
