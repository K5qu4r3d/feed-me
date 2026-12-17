package com.kevin.feed_me.mapper;

import com.kevin.feed_me.dto.UserResponse;
import com.kevin.feed_me.model.User;

public interface UserMapper {
    UserResponse toUserResponse(User user);
}
