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

/** Integration tests (H2): validation, double payment and payments of an order. */
// own in-memory database, so these payments do not affect the other test classes
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:paymentvalidation;DB_CLOSE_DELAY=-1")
class PaymentValidationIntegrationTest {

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    private void pay(String json, int expectedCode) throws Exception {
        mockMvc.perform(post("/api/payments").contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().is(expectedCode))
                .andExpect(jsonPath("$.code").value(expectedCode));
    }

    @Test
    @DisplayName("Negative: amount 0 -> 400 with field error")
    void zeroAmount() throws Exception {
        mockMvc.perform(post("/api/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":801,\"userId\":1,\"amount\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.fields.amount").exists());
    }

    @Test
    @DisplayName("Negative: missing orderId -> 400 with field error")
    void missingOrderId() throws Exception {
        mockMvc.perform(post("/api/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":1,\"amount\":100}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.orderId").exists());
    }

    @Test
    @DisplayName("Negative: unknown payment method -> 400")
    void unknownMethod() throws Exception {
        pay("{\"orderId\":802,\"userId\":1,\"amount\":100,\"paymentMethod\":\"BITCOIN\"}", 400);
    }

    @Test
    @DisplayName("Positive + negative: pay an order once (200), second time -> 409, then list its payments")
    void payOnlyOnce() throws Exception {
        String json = "{\"orderId\":803,\"userId\":1,\"amount\":250.0,\"paymentMethod\":\"card\"}";
        pay(json, 200);
        pay(json, 409);

        mockMvc.perform(get("/api/payments/order/803"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payments[0].status").value("SUCCESS"))
                .andExpect(jsonPath("$.payments[0].paymentMethod").value("CARD"))
                .andExpect(jsonPath("$.payments.length()").value(1));
    }
}
