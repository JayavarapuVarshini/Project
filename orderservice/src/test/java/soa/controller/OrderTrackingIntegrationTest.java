package soa.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

/**
 * Integration tests (H2) for order details, order history and order tracking.
 * The restaurant check is switched off in the test properties, so the price sent in the JSON is used here.
 */
// own in-memory database, so these orders do not affect the other test classes
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:ordertracking;DB_CLOSE_DELAY=-1")
class OrderTrackingIntegrationTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private long placeOrder(long userId) throws Exception {
        String json = "{\"userId\":" + userId + ",\"restaurantId\":2,"
                + "\"items\":[{\"itemId\":5,\"name\":\"Dosa\",\"quantity\":2,\"price\":80}]}";
        MvcResult result = mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderStatus").value("PLACED"))
                .andExpect(jsonPath("$.totalAmount").value(160.0))
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.orderId");
        return id.longValue();
    }

    private static String statusJson(String value) {
        return "{\"status\":\"" + value + "\"}";
    }

    @Test
    @DisplayName("Positive: get one order with total and status")
    void getOrder() throws Exception {
        long id = placeOrder(701);

        mockMvc.perform(get("/api/orders/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.order.orderId").value((int) id))
                .andExpect(jsonPath("$.order.status").value("PLACED"))
                .andExpect(jsonPath("$.order.totalAmount").value(160.0))
                .andExpect(jsonPath("$.order.items[0].price").value(80.0));
    }

    @Test
    @DisplayName("Positive: order history of one user")
    void ordersOfUser() throws Exception {
        placeOrder(702);

        mockMvc.perform(get("/api/orders/user/702"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orders[0].userId").value(702));
    }

    @Test
    @DisplayName("Positive + negative: tracking PLACED -> PAID -> DELIVERED, then no more changes")
    void tracking() throws Exception {
        long id = placeOrder(703);
        String url = "/api/orders/" + id + "/status";

        mockMvc.perform(put(url).contentType(MediaType.APPLICATION_JSON).content(statusJson("PAID")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderStatus").value("PAID"));
        mockMvc.perform(put(url).contentType(MediaType.APPLICATION_JSON).content(statusJson("PAID")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409));
        mockMvc.perform(put(url).contentType(MediaType.APPLICATION_JSON).content(statusJson("DELIVERED")))
                .andExpect(status().isOk());
        mockMvc.perform(put(url).contentType(MediaType.APPLICATION_JSON).content(statusJson("CANCELLED")))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Negative: unknown status -> 400, unknown order -> 404")
    void trackingErrors() throws Exception {
        long id = placeOrder(704);

        mockMvc.perform(put("/api/orders/" + id + "/status").contentType(MediaType.APPLICATION_JSON).content(statusJson("FLYING")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(get("/api/orders/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    @DisplayName("Negative: quantity 0 -> 400, missing restaurantId -> 400")
    void invalidOrders() throws Exception {
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":1,\"restaurantId\":2,\"items\":[{\"itemId\":5,\"quantity\":0}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":1,\"items\":[{\"itemId\":5,\"quantity\":1}]}"))
                .andExpect(status().isBadRequest());
    }
}
