package soa.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Integration tests for the Orders API with an in-memory H2 database. */
@SpringBootTest
class OrdersControllerIntegrationTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private static final String ORDER_JSON =
            "{\"userId\":1,\"restaurantId\":2,\"items\":[{\"itemId\":5,\"name\":\"Dosa\",\"quantity\":2}]}";

    @Test
    @DisplayName("Positive + contract: place an order returns code, orderId and status")
    void placeOrder() throws Exception {
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(ORDER_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.orderId").isNumber())
                .andExpect(jsonPath("$.status").value("order placed successfully"));
    }

    @Test
    @DisplayName("Positive: saved order and its items are returned by GET /api/orders")
    void getOrders() throws Exception {
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(ORDER_JSON))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.orders[0].userId").value(1))
                .andExpect(jsonPath("$.orders[0].items[0].name").value("Dosa"))
                .andExpect(jsonPath("$.orders[0].items[0].orders").doesNotExist());
    }

    @Test
    @DisplayName("Negative: order without items -> code 500 message")
    void orderWithoutItems() throws Exception {
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{\"userId\":1}"))
                .andExpect(jsonPath("$.code").value(500));
    }

    @Test
    @DisplayName("Negative: invalid JSON -> 400")
    void invalidJson() throws Exception {
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content("{oops"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }
}
