package com.example.jira.security;

import java.util.Map;

import org.bson.types.ObjectId;
import org.springframework.stereotype.Component;

import com.example.jira.model.User;
import com.example.jira.repository.UserRepository;

@Component
public class TokenChecker {

    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;

    public TokenChecker(JwtUtil jwtUtil, UserRepository userRepository) {
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
    }

    // Returns the claims only if the token is valid AND the user still exists and is active
    public Map<String, String> check(String token) {
        Map<String, String> claims = jwtUtil.validate(token);
        if (claims == null) {
            return null;
        }
        try {
            User user = userRepository.findById(new ObjectId(claims.get("id"))).orElse(null);
            if (user == null || !user.isActive()) {
                return null;
            }
        } catch (IllegalArgumentException e) {
            return null;
        }
        return claims;
    }
}