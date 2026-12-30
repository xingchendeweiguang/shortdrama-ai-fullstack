package com.shortdrama.controller;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.shortdrama.util.JwtUtil;

import com.shortdrama.common.Result;
import com.shortdrama.dto.AuthRequest;
import com.shortdrama.service.AuthService;
import java.util.Map;

@RestController
@RequestMapping("/auth")

public class AuthController {
    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private AuthService authService;

    @PostMapping("/login")
    public Result<String> login(@RequestBody AuthRequest body) {
        return Result.success(authService.loginUser(body));
    }

    @PostMapping("/register")
    public Result<String> register(@RequestBody AuthRequest body) {
        authService.registerUser(body);
        return Result.success();
    }
}
