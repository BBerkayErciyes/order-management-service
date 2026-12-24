package com.berkay.ordermanagementservice;

import com.berkay.ordermanagementservice.exception.InvalidRefreshTokenException;
import com.berkay.ordermanagementservice.service.RefreshTokenService;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RefreshTokenTest extends IntegrationTest
{
    @Autowired
    private RefreshTokenService refreshTokenService;

    @BeforeEach
    void setUp()
    {
        createCustomer(USER, "ROLE_USER");
    }

    private ResultActions send(String path, String refreshToken) throws Exception
    {
        return mvc.perform(post("/api/auth/" + path).contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + refreshToken + "\"}"));
    }

    private static String read(ResultActions result, String field) throws Exception
    {
        return JsonPath.read(result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$." + field);
    }

    private String login() throws Exception
    {
        return read(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + USER + "\",\"password\":\"" + PASSWORD + "\"}")), "refreshToken");
    }

    private int sessions()
    {
        return jdbc.queryForObject("SELECT count(*) FROM login_sessions", Integer.class);
    }

    @Test
    void refreshReturnsAWorkingAccessTokenAndANewRefreshToken() throws Exception
    {
        String first = login();
        ResultActions refreshed = send("refresh", first);

        assertThat(read(refreshed, "refreshToken")).isNotEqualTo(first);
        mvc.perform(get("/api/customers/me").header("Authorization", "Bearer " + read(refreshed, "accessToken")))
                .andExpect(status().isOk());
    }

    @Test
    void reusingAnOldTokenEndsTheSession() throws Exception
    {
        String first = login();
        String second = read(send("refresh", first), "refreshToken");

        send("refresh", first).andExpect(status().isUnauthorized())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        send("refresh", second).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutEndsOnlyThatSession() throws Exception
    {
        String phone = login();
        String laptop = login();

        send("logout", phone).andExpect(status().isNoContent());
        send("logout", phone).andExpect(status().isNoContent());

        send("refresh", phone).andExpect(status().isUnauthorized());
        send("refresh", laptop).andExpect(status().isOk());
    }

    @Test
    void expiredAndMalformedTokensAreRejected() throws Exception
    {
        String token = login();
        jdbc.update("UPDATE login_sessions SET expires_at = now() - interval '1 second'");
        send("refresh", token).andExpect(status().isUnauthorized());
        send("refresh", "junk").andExpect(status().isUnauthorized());
        send("refresh", "").andExpect(status().isBadRequest());
        send("logout", "junk").andExpect(status().isNoContent());
    }

    @Test
    void loginRemovesExpiredSessions() throws Exception
    {
        login();
        jdbc.update("UPDATE login_sessions SET expires_at = now() - interval '1 second'");
        login();
        assertThat(sessions()).isEqualTo(1);
    }

    @Test
    void theDatabaseHoldsOnlyAHash() throws Exception
    {
        String secret = login().split("\\.")[1];
        assertThat(jdbc.queryForObject("SELECT token_hash FROM login_sessions", String.class)).hasSize(64).isNotEqualTo(secret);
    }

    @Test
    void oneTokenCannotBeUsedTwiceAtTheSameTime() throws Exception
    {
        String token = login();

        List<Throwable> results = Concurrently.run(10, i -> refreshTokenService.rotate(token));

        assertThat(results).filteredOn(r -> r == null).hasSize(1);
        assertThat(results).filteredOn(r -> r != null).allMatch(InvalidRefreshTokenException.class::isInstance);
        assertThat(sessions()).isZero();
    }
}
