package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DirtiesContext
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "spring.flyway.target=4")
class CustomerNameMigrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private TestRestTemplate api;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DataSource dataSource;

    @Test
    @Timeout(60)
    void ordersRemainAvailableWhileDroppingFullName() throws Exception {
        jdbc.update("INSERT INTO customers (full_name, address) VALUES ('Анна Де Вега', 'Москва')");
        assertThat(jdbc.queryForMap("SELECT first_name, last_name FROM customers"))
                .containsEntry("first_name", "Анна").containsEntry("last_name", "Де Вега");

        JsonNode product = api.postForObject("/products", Map.of("name", "Refactoring", "price", 40), JsonNode.class);
        long productId = product.get("id").asLong();
        createOrder(productId, "Анна Де Вега");
        createOrder(productId, "Иван");
        assertThat(jdbc.queryForList("SELECT full_name FROM customers", String.class))
                .containsExactlyInAnyOrder("Анна Де Вега", "Иван");

        migrateUnderLoad(productId);

        assertThat(jdbc.queryForList("""
                SELECT column_name FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'customers'
                """, String.class)).contains("first_name", "last_name").doesNotContain("full_name");
        createOrder(productId, "Иван");
        checkOrders();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM customers", Integer.class)).isEqualTo(2);
    }

    private void migrateUnderLoad(long productId) throws Exception {
        Flyway flyway = Flyway.configure().dataSource(dataSource).load();
        List<Runnable> requests = List.of(this::checkOrders, this::checkOrders,
                () -> createOrder(productId, "Анна Де Вега"));
        CountDownLatch ready = new CountDownLatch(requests.size());
        AtomicBoolean running = new AtomicBoolean(true);
        List<Future<Integer>> workers = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(requests.size())) {
            for (Runnable request : requests) {
                workers.add(pool.submit(() -> {
                    request.run();
                    ready.countDown();
                    int count = 0;
                    while (running.get()) {
                        request.run();
                        count++;
                    }
                    return count;
                }));
            }
            try {
                assertThat(ready.await(15, TimeUnit.SECONDS)).isTrue();
                assertThat(flyway.migrate().migrationsExecuted).isEqualTo(1);
            } finally {
                running.set(false);
            }
            for (Future<Integer> worker : workers) {
                assertThat(worker.get(10, TimeUnit.SECONDS)).isPositive();
            }
        }
    }

    private void createOrder(long productId, String name) {
        var request = new CreateOrderRequest(name, "Москва", null, "regular", null,
                List.of(new CreateOrderRequest.Item(productId, 1)));
        var response = api.postForEntity("/orders", request, JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().path("id").asLong()).isPositive();
    }

    private void checkOrders() {
        var response = api.getForEntity("/orders", JsonNode[].class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).extracting(order -> order.path("customerFullName").asText())
                .contains("Анна Де Вега", "Иван").containsOnly("Анна Де Вега", "Иван");
    }
}
