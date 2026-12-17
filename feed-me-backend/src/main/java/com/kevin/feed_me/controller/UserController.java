package com.kevin.feed_me.controller;

import com.kevin.feed_me.dto.UserResponse;
import com.kevin.feed_me.services.FeedService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {
    private final FeedService feedService;

    @GetMapping
    public List<UserResponse> getUsers() {
        return feedService.getUsers();
    }
}
