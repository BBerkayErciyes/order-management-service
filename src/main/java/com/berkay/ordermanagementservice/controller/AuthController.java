package com.berkay.ordermanagementservice.controller;

import com.berkay.ordermanagementservice.dto.CustomerResponse;
import com.berkay.ordermanagementservice.dto.LoginRequest;
import com.berkay.ordermanagementservice.dto.RegisterRequest;
import com.berkay.ordermanagementservice.dto.TokenResponse;
import com.berkay.ordermanagementservice.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController
{
    private final AuthService authService;

    public AuthController(AuthService authService)
    {
        this.authService = authService;
    }

    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request)
    {
        return authService.login(request);
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public CustomerResponse register(@Valid @RequestBody RegisterRequest request)
    {
        return authService.register(request);
    }
}
