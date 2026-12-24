package com.berkay.ordermanagementservice;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(OutputCaptureExtension.class)
class OperationsTest extends IntegrationTest
{
    private static final String UUID_PATTERN = "[0-9a-f-]{36}";

    @Test
    void healthIsPublicButShowsNoDetails() throws Exception
    {
        for (String path : new String[] {"/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"})
        {
            mvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("UP"))
                    .andExpect(jsonPath("$.components").doesNotExist());
        }
    }

    @Test
    void otherActuatorEndpointsAreNotExposed() throws Exception
    {
        createCustomer(ADMIN, "ROLE_ADMIN");
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
        mvc.perform(get("/actuator/env").with(as(ADMIN))).andExpect(status().isNotFound());
    }

    @Test
    void everyResponseHasARequestId() throws Exception
    {
        mvc.perform(get("/api/products")).andExpect(header().string("X-Request-Id", matchesPattern(UUID_PATTERN)));
        mvc.perform(get("/api/products").header("X-Request-Id", "my-id-1")).andExpect(header().string("X-Request-Id", "my-id-1"));
        mvc.perform(get("/api/products").header("X-Request-Id", "bad id\nfake log line"))
                .andExpect(header().string("X-Request-Id", matchesPattern(UUID_PATTERN)));
        assertThat(MDC.get("requestId")).isNull();
    }

    @Test
    void logLinesCarryTheRequestId(CapturedOutput output) throws Exception
    {
        for (int i = 0; i < 6; i++)
        {
            mvc.perform(post("/api/auth/login").header("X-Request-Id", "trace-" + i).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\"traced@example.com\",\"password\":\"wrong\"}"));
        }
        assertThat(output.getOut().lines().filter(line -> line.contains("Login blocked")))
                .hasSize(1).allMatch(line -> line.contains("[trace-5]"));
    }
}
