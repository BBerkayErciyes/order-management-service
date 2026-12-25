package com.berkay.ordermanagementservice;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import com.berkay.ordermanagementservice.service.JwtService;
import com.berkay.ordermanagementservice.util.DataSeeder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SecurityTest extends IntegrationTest
{
    @Autowired
    private ApplicationContext context;

    @BeforeEach
    void setUp()
    {
        createCustomer(USER, "ROLE_USER");
        createCustomer(ADMIN, "ROLE_ADMIN");
    }

    @Test
    void demoDataIsNotLoadedOutsideTheDevProfile()
    {
        assertThat(context.getBeansOfType(DataSeeder.class)).isEmpty();
    }

    @Test
    void registerThenLoginThenReadProfile() throws Exception
    {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"Ada","lastName":"Lovelace","email":"Ada@Example.com","password":"long-enough","phone":"+90 555 123 4567"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.role").value("ROLE_USER"))
                .andExpect(jsonPath("$.password").doesNotExist());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"ADA@example.com","password":"long-enough"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900));

        mvc.perform(get("/api/customers/me").with(as("ada@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Ada"));
    }

    @Test
    void profileNeverContainsThePasswordHash() throws Exception
    {
        mvc.perform(get("/api/customers/me").with(as(USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(put("/api/customers/me").with(as(USER)).contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"555-000-1111\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("555-000-1111"))
                .andExpect(jsonPath("$.firstName").value("Test"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void registrationRejectsBadInput() throws Exception
    {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("email")))
                .andExpect(jsonPath("$.errors[*].field", hasItem("password")));
    }

    @Test
    void registrationRejectsAPasswordBcryptCannotHash() throws Exception
    {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"A","lastName":"B","email":"long@example.com","password":"%s"}""".formatted("ş".repeat(40))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void registrationRejectsAUsedEmail() throws Exception
    {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                        {"firstName":"A","lastName":"B","email":"USER@example.com","password":"long-enough"}"""))
                .andExpect(status().isConflict());
    }

    @Test
    void wrongPasswordIs401() throws Exception
    {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"user@example.com","password":"wrong"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Email or password is incorrect."));
    }

    @Test
    void missingBadOrOrphanedTokenIs401() throws Exception
    {
        mvc.perform(get("/api/products"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(get("/api/products").header("Authorization", "Bearer junk")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/products").with(as("deleted@example.com"))).andExpect(status().isUnauthorized());
    }

    @Test
    void userCannotUseAdminEndpoints() throws Exception
    {
        mvc.perform(get("/api/orders/admin/all").with(as(USER)))
                .andExpect(status().isForbidden())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(delete("/api/products/1").with(as(USER))).andExpect(status().isForbidden());
        mvc.perform(get("/api/orders/admin/all").with(as(ADMIN))).andExpect(status().isOk());
    }

    @Test
    void unknownPathAndMethodAreProblemDetails() throws Exception
    {
        mvc.perform(get("/api/nope").with(as(USER)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(delete("/api/customers/me").with(as(USER)))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void loginWithAMalformedEmailIsABadRequest() throws Exception
    {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"a\\u0000@example.com\",\"password\":\"x\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void requestsBlockedByTheFirewallAreProblemDetails() throws Exception
    {
        mvc.perform(get(URI.create("/api//products")).with(as(USER)))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void repeatedWrongPasswordsAreBlocked() throws Exception
    {
        String wrong = "{\"email\":\"limited@example.com\",\"password\":\"wrong\"}";
        for (int i = 0; i < 5; i++)
        {
            mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(wrong)).andExpect(status().isUnauthorized());
        }
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(wrong))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void docsAreOffOutsideTheDevProfile() throws Exception
    {
        for (String path : List.of("/v3/api-docs", "/swagger-ui.html", "/swagger-ui/index.html"))
        {
            mvc.perform(get(path)).andExpect(status().isNotFound());
        }
    }

    @Test
    void expiredAndTamperedAccessTokensGet401(@Value("${app.jwt.secret}") String secret) throws Exception
    {
        String valid = new JwtService(secret, Duration.ofMinutes(1)).generateToken(USER);
        String expired = new JwtService(secret, Duration.ofMinutes(-1)).generateToken(USER);
        String[] parts = valid.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        // A user who writes the admin's email into their own token
        String tampered = parts[0] + "." + Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.replace(USER, ADMIN).getBytes(StandardCharsets.UTF_8)) + "." + parts[2];

        mvc.perform(get("/api/products").header("Authorization", "Bearer " + valid)).andExpect(status().isOk());
        for (String token : List.of(expired, tampered))
        {
            mvc.perform(get("/api/products").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        }
    }
}
