package com.berkay.ordermanagementservice.service;

import com.berkay.ordermanagementservice.dto.CustomerResponse;
import com.berkay.ordermanagementservice.dto.LoginRequest;
import com.berkay.ordermanagementservice.dto.RegisterRequest;
import com.berkay.ordermanagementservice.dto.TokenResponse;
import com.berkay.ordermanagementservice.entity.Customer;
import com.berkay.ordermanagementservice.exception.EmailAlreadyUsedException;
import com.berkay.ordermanagementservice.exception.InvalidRequestException;
import com.berkay.ordermanagementservice.repository.CustomerRepository;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class AuthService
{
    private static final int BCRYPT_MAX_BYTES = 72;

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final LoginRateLimiter rateLimiter;
    private final AppMetrics metrics;
    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(AuthenticationManager authenticationManager, JwtService jwtService, RefreshTokenService refreshTokenService, LoginRateLimiter rateLimiter, AppMetrics metrics, CustomerRepository customerRepository, PasswordEncoder passwordEncoder)
    {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.rateLimiter = rateLimiter;
        this.metrics = metrics;
        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public TokenResponse login(LoginRequest request, String address)
    {
        String email = normalizeEmail(request.email());
        rateLimiter.beforeLogin(email, address);
        Authentication authentication;
        try
        {
            authentication = authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.password()));
        }
        catch (BadCredentialsException e)
        {
            metrics.login(AppMetrics.Login.FAILED);
            throw e;
        }
        rateLimiter.loginSucceeded(email, address);
        metrics.login(AppMetrics.Login.SUCCESS);
        return tokens(authentication.getName(), refreshTokenService.startSession(authentication.getName()));
    }

    public TokenResponse refresh(String refreshToken)
    {
        RefreshTokenService.Rotated rotated = refreshTokenService.rotate(refreshToken);
        return tokens(rotated.email(), rotated.refreshToken());
    }

    public void logout(String refreshToken)
    {
        refreshTokenService.endSession(refreshToken);
    }

    private TokenResponse tokens(String email, String refreshToken)
    {
        return new TokenResponse(jwtService.generateToken(email), "Bearer", jwtService.getExpiration().toSeconds(), refreshToken);
    }

    public CustomerResponse register(RegisterRequest request)
    {
        // @Size counts characters, BCrypt counts bytes
        if (request.password().getBytes(StandardCharsets.UTF_8).length > BCRYPT_MAX_BYTES)
        {
            throw new InvalidRequestException("Password is too long.");
        }

        String email = normalizeEmail(request.email());
        if (customerRepository.findByEmail(email).isPresent())
        {
            throw new EmailAlreadyUsedException("This email address is already in use.");
        }

        Customer customer = new Customer();
        customer.setFirstName(request.firstName());
        customer.setLastName(request.lastName());
        customer.setEmail(email);
        customer.setPhone(request.phone());
        customer.setPassword(passwordEncoder.encode(request.password()));
        customer.setRole("ROLE_USER");
        // Two simultaneous registrations can both pass the check above; the unique constraint stops the second one.
        return CustomerResponse.from(customerRepository.save(customer));
    }

    private static String normalizeEmail(String email)
    {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
