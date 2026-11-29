package soa.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
 * Integration tests: full Spring Boot context with JPA on an in-memory H2 database.
 * Tests the REST API end to end: controller -> service -> repository -> database.
 */
@SpringBootTest
class RestaurantControllerIntegrationTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private long createRestaurant(String name, String location) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/restaurants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"location\":\"" + location + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.restaurant.name").value(name))
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), "$.restaurant.id");
        return id.longValue();
    }

    @Test
    @DisplayName("Positive: create, list, update and delete a restaurant")
    void crudFlow() throws Exception {
        long id = createRestaurant("A2B", "Chennai");

        mockMvc.perform(get("/api/restaurants"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.restaurants").isArray());

        mockMvc.perform(put("/api/restaurants/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A2B Veg\",\"location\":\"Madurai\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.restaurant.location").value("Madurai"));

        mockMvc.perform(delete("/api/restaurants/" + id))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("Restaurant deleted successfully"));
    }

    @Test
    @DisplayName("Negative: update / delete a restaurant that does not exist -> code 404")
    void notFound() throws Exception {
        mockMvc.perform(put("/api/restaurants/999999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"X\",\"location\":\"Y\"}"))
                .andExpect(jsonPath("$.code").value(404));

        mockMvc.perform(delete("/api/restaurants/999999"))
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("Restaurant not found"));
    }

    @Test
    @DisplayName("Negative: invalid JSON -> 400, invalid id -> 400")
    void badRequests() throws Exception {
        mockMvc.perform(post("/api/restaurants")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{name:"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));

        mockMvc.perform(delete("/api/restaurants/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("Positive: add and list menu items (contract: code + menuItem fields)")
    void menuItems() throws Exception {
        mockMvc.perform(post("/api/menuitems")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Dosa\",\"price\":80,\"restaurantId\":1,\"available\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.menuItem.id").isNumber())
                .andExpect(jsonPath("$.menuItem.name").value("Dosa"))
                .andExpect(jsonPath("$.menuItem.price").value(80.0))
                .andExpect(jsonPath("$.menuItem.available").value(true));

        mockMvc.perform(get("/api/menuitems"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuItems").isArray());
    }
}
