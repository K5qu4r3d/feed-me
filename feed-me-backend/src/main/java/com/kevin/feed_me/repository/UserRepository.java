package com.kevin.feed_me.repository;

import com.kevin.feed_me.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, String> {}