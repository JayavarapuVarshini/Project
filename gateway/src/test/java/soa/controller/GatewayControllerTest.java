package soa.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.client.HttpClientErrorException;

import soa.exception.GlobalExceptionHandler;
import soa.exception.ServiceNotFoundException;
import soa.service.GatewayService;

/** Tests the gateway controllers and the gateway error handling through MockMvc. */
class GatewayControllerTest {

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
    @DisplayName("Positive: GET /gateway/ORDERSERVICE/orders returns the service response")
    void getOrders() throws Exception {
        when(gatewayService.invokeService(HttpMethod.GET, "ORDERSERVICE", "orders", null))
                .thenReturn("{\"code\":200,\"orders\":[]}");

        mockMvc.perform(get("/gateway/ORDERSERVICE/orders"))
                .andExpect(status().isOk())
                .andExpect(content().string("{\"code\":200,\"orders\":[]}"));
    }

    @Test
    @DisplayName("Positive: POST body is passed to the service")
    void postPayment() throws Exception {
        when(gatewayService.invokeService(eq(HttpMethod.POST), eq("PAYMENTSERVICE"), eq("payments"), any()))
                .thenReturn("{\"code\":200}");

        mockMvc.perform(post("/gateway/PAYMENTSERVICE/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":1,\"amount\":100}"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Negative: unknown service -> 503 JSON")
    void unknownService() throws Exception {
        when(gatewayService.invokeService(HttpMethod.GET, "NOSUCH", "things", null))
                .thenThrow(new ServiceNotFoundException("NOSUCH"));

        mockMvc.perform(get("/gateway/NOSUCH/things"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value(503))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("NOSUCH")));
    }

    @Test
    @DisplayName("Negative: 429 from traffic service is passed to the client with Retry-After")
    void tooManyRequestsPassedThrough() throws Exception {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Retry-After", "30");
        when(gatewayService.invokeService(HttpMethod.GET, "TRAFFICSERVICE", "traffic/try/ravi", null))
                .thenThrow(HttpClientErrorException.create(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests",
                        headers, "{\"code\":429}".getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8));

        mockMvc.perform(get("/gateway/traffic/try/ravi"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(jsonPath("$.code").value(429));
    }

    @Test
    @DisplayName("Traffic routes go to TRAFFICSERVICE through service discovery")
    void trafficRoutes() throws Exception {
        when(gatewayService.invokeService(HttpMethod.GET, "TRAFFICSERVICE", "traffic/status", null))
                .thenReturn("{\"code\":200,\"dayType\":\"PEAK\"}");

        mockMvc.perform(get("/gateway/traffic/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dayType").value("PEAK"));

        mockMvc.perform(post("/gateway/traffic/reset")).andExpect(status().isOk());
        verify(gatewayService).invokeService(eq(HttpMethod.POST), eq("TRAFFICSERVICE"), eq("traffic/reset"), isNull());
    }

    @Test
    @DisplayName("Negative: invalid JSON body -> 400")
    void invalidJson() throws Exception {
        mockMvc.perform(post("/gateway/ORDERSERVICE/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }
}
