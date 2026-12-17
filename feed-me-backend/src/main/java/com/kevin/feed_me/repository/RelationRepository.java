package com.kevin.feed_me.repository;

import com.kevin.feed_me.model.Relation;
import com.kevin.feed_me.model.RelationId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RelationRepository
        extends JpaRepository<Relation, RelationId> {
    List<Relation> findByFollower_Id(String followerId);
    List<Relation> findByTargetUser_Id(String targetUserId);
    long countByFollower_Id(String followerId);
}