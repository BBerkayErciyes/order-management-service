package com.berkay.ordermanagementservice;

import com.berkay.ordermanagementservice.service.JwtService;
import com.berkay.ordermanagementservice.service.WebhookSignature;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import java.math.BigDecimal;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs the whole app against one PostgreSQL and one Redis container shared by all integration tests. */
@Tag("integration")
@SpringBootTest
@TestPropertySource(properties = {
        "app.jwt.secret=" + IntegrationTest.JWT_SECRET,
        "app.payment.webhook-secret=test-only-webhook-secret-1234567890",
        // Tests call the job themselves
        "app.payment.expiry-interval=1d"})
@AutoConfigureMockMvc
public abstract class IntegrationTest
{
    /** Test-only key. */
    protected static final String JWT_SECRET = "dGVzdC1vbmx5LWtleS10ZXN0LW9ubHkta2V5LTEyMzQ1Njc4";
    protected static final String USER = "user@example.com";
    protected static final String ADMIN = "admin@example.com";
    protected static final String PASSWORD = "correct-horse";

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    @ServiceConnection(name = "redis")
    protected static final GenericContainer<?> REDIS = new GenericContainer<>("redis:8-alpine").withExposedPorts(6379);

    static
    {
        REDIS.start();
        POSTGRES.start();
    }

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected StringRedisTemplate redis;

    @Autowired
    protected WebhookSignature signature;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @BeforeEach
    void cleanDatabase()
    {
        jdbc.execute("TRUNCATE customers, products, categories RESTART IDENTITY CASCADE");
        redis.execute((RedisCallback<Object>) connection ->
        {
            connection.serverCommands().flushDb();
            return null;
        });
    }

    protected void createCustomer(String email, String role)
    {
        jdbc.update("INSERT INTO customers (first_name, last_name, email, password, role) VALUES ('Test', 'Person', ?, ?, ?)",
                email, passwordEncoder.encode(PASSWORD), role);
    }

    protected long createProduct(String name, String price, int stock)
    {
        return jdbc.queryForObject("INSERT INTO products (name, price, stock_quantity) VALUES (?, ?, ?) RETURNING id",
                Long.class, name, new BigDecimal(price), stock);
    }

    protected int stockOf(long productId)
    {
        return jdbc.queryForObject("SELECT stock_quantity FROM products WHERE id = ?", Integer.class, productId);
    }

    protected ResultActions webhook(String body, String signatureHeader) throws Exception
    {
        var request = post("/api/webhooks/payments").contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(signatureHeader == null ? request : request.header(WebhookSignature.HEADER, signatureHeader));
    }

    protected void payOrder(long id) throws Exception
    {
        String body = jdbc.queryForObject("""
                SELECT json_build_object('id', 'evt-' || id, 'type', 'payment.succeeded', 'reference', payment_reference, 'amount', total_price)::text
                FROM orders WHERE id = ?""", String.class, id);
        webhook(body, signature.sign(body.getBytes())).andExpect(status().isNoContent());
    }

    /** Adds a real token, so the request goes through the JWT filter. */
    protected RequestPostProcessor as(String email)
    {
        return request ->
        {
            request.addHeader("Authorization", "Bearer " + jwtService.generateToken(email));
            return request;
        };
    }
}
