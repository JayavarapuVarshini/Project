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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.jayway.jsonpath.JsonPath;

/**
 * Integration tests (H2) for the endpoints the order service uses (menu item by id),
 * the menu of a restaurant, restaurant by id and input validation.
 */
// own in-memory database, so this data does not affect the other test classes
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:menulookup;DB_CLOSE_DELAY=-1")
class MenuLookupIntegrationTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private long create(String url, String json, String idPath) throws Exception {
        MvcResult result = mockMvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isOk())
                .andReturn();
        Number id = JsonPath.read(result.getResponse().getContentAsString(), idPath);
        return id.longValue();
    }

    @Test
    @DisplayName("Positive: menu item by id, menu of a restaurant, restaurant by id")
    void lookups() throws Exception {
        long restaurantId = create("/api/restaurants", "{\"name\":\"Saravana Bhavan\",\"location\":\"Chennai\"}", "$.restaurant.id");
        long itemId = create("/api/menuitems",
                "{\"name\":\"Pongal\",\"price\":60,\"restaurantId\":" + restaurantId + ",\"available\":true}", "$.menuItem.id");

        mockMvc.perform(get("/api/menuitems/" + itemId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.menuItem.name").value("Pongal"))
                .andExpect(jsonPath("$.menuItem.price").value(60.0))
                .andExpect(jsonPath("$.menuItem.restaurantId").value((int) restaurantId))
                .andExpect(jsonPath("$.menuItem.available").value(true));

        mockMvc.perform(get("/api/restaurants/" + restaurantId + "/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuItems[0].name").value("Pongal"));

        mockMvc.perform(get("/api/restaurants/" + restaurantId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.restaurant.name").value("Saravana Bhavan"));
    }

    @Test
    @DisplayName("Negative: unknown menu item / restaurant -> 404")
    void notFound() throws Exception {
        mockMvc.perform(get("/api/menuitems/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
        mockMvc.perform(get("/api/restaurants/999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Restaurant not found"));
    }

    @Test
    @DisplayName("Negative: validation -> 400 with field errors")
    void validation() throws Exception {
        mockMvc.perform(post("/api/restaurants").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"location\":\"Chennai\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.fields.name").exists());
        mockMvc.perform(post("/api/menuitems").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Vada\",\"price\":0,\"restaurantId\":1,\"available\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.price").exists());
        mockMvc.perform(post("/api/menuitems").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Vada\",\"price\":30,\"available\":true}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.restaurantId").exists());
    }
}
