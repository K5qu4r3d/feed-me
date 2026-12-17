package com.kevin.feed_me.mapper.impl;

import com.kevin.feed_me.dto.UserResponse;
import com.kevin.feed_me.mapper.UserMapper;
import com.kevin.feed_me.model.User;

public class UserMapperImpl implements UserMapper {
    @Override
    public UserResponse toUserResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getHandle(),
                user.getName(),
                user.getHandle(),
                user.isHotUser()
        );
    }
}
