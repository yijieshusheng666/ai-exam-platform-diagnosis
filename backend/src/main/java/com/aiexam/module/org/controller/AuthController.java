package com.aiexam.module.org.controller;

import org.springframework.beans.factory.annotation.Value;
import com.aiexam.common.ApiResponse;
import com.aiexam.module.org.service.AuthService;
import com.aiexam.security.RequireRole;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    public static class LoginRequest {
        @NotBlank(message = "用户名不能为空")
        private String username;
        @NotBlank(message = "密码不能为空")
        private String password;

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    @GetMapping("/config")
    @RequireRole(anonymous = true)
    public ApiResponse<Map<String, Object>> config(
            @Value("${aiexam.seed.enabled:false}") boolean demo,
            @Value("${aiexam.model.provider:local}") String provider) {
        return ApiResponse.ok(Map.of("demo", demo, "modelProvider", provider));
    }

    @PostMapping("/login")
    @RequireRole(anonymous = true)
    public ApiResponse<Map<String, Object>> login(@Valid @RequestBody LoginRequest req) {
        return ApiResponse.ok(authService.login(req.getUsername(), req.getPassword()));
    }

    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me() {
        return ApiResponse.ok(authService.currentProfile());
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout() {
        authService.logout();
        return ApiResponse.ok();
    }
}
