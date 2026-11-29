package soa.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import soa.exception.GlobalExceptionHandler;
import soa.service.GatewayService;

/** Gateway routing for the new nested URLs (order details, order history, restaurant menu, order tracking). */
class GatewayNestedRoutesTest {

    private GatewayService gatewayService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        gatewayService = mock(GatewayService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new GatewayController(gatewayService),
                                 new TrafficGatewayController(gatewayService, "TRAFFICSERVICE"))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /gateway/ORDERSERVICE/orders/5 -> ORDERSERVICE orders/5")
    void orderById() throws Exception {
        when(gatewayService.invokeService(HttpMethod.GET, "ORDERSERVICE", "orders/5", null))
                .thenReturn("{\"code\":200}");

        mockMvc.perform(get("/gateway/ORDERSERVICE/orders/5"))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"code\":200}"));
    }

    @Test
    @DisplayName("GET /gateway/ORDERSERVICE/orders/user/1 and /gateway/RESTAURANTSERVICE/restaurants/1/menu")
    void nestedGets() throws Exception {
        when(gatewayService.invokeService(HttpMethod.GET, "ORDERSERVICE", "orders/user/1", null))
                .thenReturn("{\"orders\":[]}");
        when(gatewayService.invokeService(HttpMethod.GET, "RESTAURANTSERVICE", "restaurants/1/menu", null))
                .thenReturn("{\"menuItems\":[]}");

        mockMvc.perform(get("/gateway/ORDERSERVICE/orders/user/1"))
                .andExpect(content().string("{\"orders\":[]}"));
        mockMvc.perform(get("/gateway/RESTAURANTSERVICE/restaurants/1/menu"))
                .andExpect(content().string("{\"menuItems\":[]}"));
    }

    @Test
    @DisplayName("PUT /gateway/ORDERSERVICE/orders/5/status -> ORDERSERVICE orders/5/status with the body")
    void orderStatus() throws Exception {
        when(gatewayService.invokeService(eq(HttpMethod.PUT), eq("ORDERSERVICE"), eq("orders/5/status"), any()))
                .thenReturn("{\"orderStatus\":\"DELIVERED\"}");

        mockMvc.perform(put("/gateway/ORDERSERVICE/orders/5/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"DELIVERED\"}"))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"orderStatus\":\"DELIVERED\"}"));
        verify(gatewayService).invokeService(eq(HttpMethod.PUT), eq("ORDERSERVICE"), eq("orders/5/status"), any());
    }

    @Test
    @DisplayName("Traffic URLs still go to the traffic controller, not to the new generic route")
    void trafficStillWorks() throws Exception {
        when(gatewayService.invokeService(HttpMethod.GET, "TRAFFICSERVICE", "traffic/customers/ravi", null))
                .thenReturn("{\"customerId\":\"ravi\"}");

        mockMvc.perform(get("/gateway/traffic/customers/ravi"))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"customerId\":\"ravi\"}"));
    }
}
