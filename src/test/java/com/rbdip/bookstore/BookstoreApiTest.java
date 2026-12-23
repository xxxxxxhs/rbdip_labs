package com.rbdip.bookstore;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.rbdip.bookstore.order.CreateOrderRequest;
import com.rbdip.bookstore.order.CreateOrderRequest.Item;
import com.rbdip.bookstore.purchase.PurchaseLookup;
import com.rbdip.bookstore.reference.AbstractIntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

class BookstoreApiTest extends AbstractIntegrationTest {

    private static final String CUSTOMER = "Анна Де Вега";

    @Autowired
    private PurchaseLookup purchases;

    @Test
    void listingKeepsRepeatedProductsAndDefaultsMissingQuantityToOne() {
        long first = createProduct("Refactoring");
        long second = createProduct("Clean Code");
        createOrder(new Item(first, 3), new Item(second, null), new Item(first, 2));

        var response = restTemplate.getForEntity("/orders", JsonNode[].class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).singleElement().satisfies(order -> {
            assertThat(order.path("customerFullName").asText()).isEqualTo(CUSTOMER);
            assertThat(order.path("items")).extracting(item -> item.path("productName").asText())
                    .containsExactly("Refactoring", "Clean Code", "Refactoring");
            assertThat(order.path("items")).extracting(item -> item.path("quantity").asInt())
                    .containsExactly(3, 1, 2);
        });
    }

    @ParameterizedTest
    @CsvSource({
        ",      Москва, customerFullName is required",
        "'  ',  Москва, customerFullName is required",
        "Анна,        , customerAddress is required",
        "Анна,  '  ',   customerAddress is required"
    })
    void requiresCustomerNameAndAddress(String name, String address, String expectedError) {
        var request = new CreateOrderRequest(name, address, null, "regular", null,
                List.of(new Item(createProduct("Refactoring"), 1)));

        assertRejected(request, expectedError);
    }

    @Test
    void rejectsMissingItemList() {
        var request = new CreateOrderRequest(CUSTOMER, "Москва", null, "regular", null, null);

        assertRejected(request, "order must contain at least one item");
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void invalidSecondItemLeavesNoPartialOrder(int quantity) {
        long product = createProduct("Refactoring");
        var request = orderRequest(new Item(product, 1), new Item(product, quantity));

        assertRejected(request, "quantity must be positive");
    }

    @Test
    void catalogKeepsProductsWithTheSameTitleDistinct() {
        long first = createProduct("Refactoring");
        long second = createProduct("Refactoring");

        var catalog = restTemplate.getForObject("/products", JsonNode[].class);

        assertThat(first).isNotEqualTo(second);
        assertThat(catalog).extracting(product -> product.path("id").asLong())
                .containsExactlyInAnyOrder(first, second);
    }

    @Test
    void matchesPurchasesByBothCustomerAndProductId() {
        long purchased = createProduct("Refactoring");
        long otherEdition = createProduct("Refactoring");
        createOrder(new Item(purchased, 1));

        assertThat(purchases.hasPurchased(purchased, CUSTOMER)).isTrue();
        assertThat(purchases.hasPurchased(purchased, "Другая Анна")).isFalse();
        assertThat(purchases.hasPurchased(otherEdition, CUSTOMER)).isFalse();
    }

    @Test
    void acceptsNamedReviewWithoutMatchingPurchase() {
        long product = createProduct("Refactoring");

        addReview(product, Map.of("authorName", CUSTOMER, "rating", 3));

        assertThat(reviews(product)).singleElement().satisfies(review ->
                assertThat(review.path("authorName").asText()).isEqualTo(CUSTOMER));
    }

    @Test
    void reviewsStayWithTheirProductAndPreserveAnonymousDefaults() {
        long first = createProduct("Refactoring");
        long second = createProduct("Clean Code");
        createOrder(new Item(first, 1));
        addReview(first, Map.of("authorName", CUSTOMER, "rating", 5, "comment", "Отличная книга"));
        addReview(second, Map.of("rating", 4));

        assertThat(reviews(first)).singleElement().satisfies(review -> {
            assertThat(review.path("authorName").asText()).isEqualTo(CUSTOMER);
            assertThat(review.path("rating").asInt()).isEqualTo(5);
            assertThat(review.get("comment").asText()).isEqualTo("Отличная книга");
        });
        assertThat(reviews(second)).singleElement().satisfies(review -> {
            assertThat(review.path("authorName").asText()).isEqualTo("anonymous");
            assertThat(review.path("rating").asInt()).isEqualTo(4);
            assertThat(review.get("comment").asText()).isEmpty();
        });
    }

    private long createProduct(String name) {
        var response = restTemplate.postForEntity("/products", Map.of("name", name, "price", 50), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody().get("id").asLong();
    }

    private CreateOrderRequest orderRequest(Item... items) {
        return new CreateOrderRequest(CUSTOMER, "Москва", null, "regular", null, List.of(items));
    }

    private void createOrder(Item... items) {
        var response = restTemplate.postForEntity("/orders", orderRequest(items), JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private void assertRejected(CreateOrderRequest request, String error) {
        var response = restTemplate.postForEntity("/orders", request, JsonNode.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().path("error").asText()).isEqualTo(error);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM orders", Long.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM order_items", Long.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM customers", Long.class)).isZero();
    }

    private void addReview(long productId, Map<String, Object> body) {
        var response = restTemplate.postForEntity("/products/{id}/reviews", body, JsonNode.class, productId);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody().path("id").asLong()).isPositive();
    }

    private JsonNode[] reviews(long productId) {
        return restTemplate.getForObject("/products/{id}/reviews", JsonNode[].class, productId);
    }
}
