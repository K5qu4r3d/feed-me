package com.kevin.feed_me.dto;

public record UserResponse(String id,
                           String handle,
                           String name,
                           String bio,
                           boolean hotUser) {}