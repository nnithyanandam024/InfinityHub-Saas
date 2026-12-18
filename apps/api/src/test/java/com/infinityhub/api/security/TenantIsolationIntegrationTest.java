package com.infinityhub.api.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TenantIsolationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private JsonNode login(String email, String password) throws Exception {
        String body = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void hibernateFilterIsolatesProductsAndPreventsCrossTenantMutation() throws Exception {
        JsonNode abcAuth = login("rajesh@abcsupermarket.in", "password123");
        String abcToken = abcAuth.get("accessToken").asText();

        JsonNode cityAuth = login("arvind@cityretailtools.com", "password123");
        String cityToken = cityAuth.get("accessToken").asText();

        // ABC Supermarket sees only its products (no prod-city-1)
        MvcResult abcProductsRes = mockMvc.perform(get("/api/v1/inventory/products")
                        .header("Authorization", "Bearer " + abcToken))
                .andExpect(status().isOk())
                .andReturn();
        String abcProductsJson = abcProductsRes.getResponse().getContentAsString();
        assertThat(abcProductsJson).contains("Ponni Boiled Rice");
        assertThat(abcProductsJson).doesNotContain("Bosch Impact Drill");

        // City Retail sees only its products (no prod-abc-1)
        MvcResult cityProductsRes = mockMvc.perform(get("/api/v1/inventory/products")
                        .header("Authorization", "Bearer " + cityToken))
                .andExpect(status().isOk())
                .andReturn();
        String cityProductsJson = cityProductsRes.getResponse().getContentAsString();
        assertThat(cityProductsJson).contains("Bosch Impact Drill");
        assertThat(cityProductsJson).doesNotContain("Ponni Boiled Rice");

        // ABC Supermarket attempting to mutate City Retail's prod-city-1 is blocked (403/404)
        MvcResult crossRes = mockMvc.perform(post("/api/v1/inventory/stock/adjust")
                        .header("Authorization", "Bearer " + abcToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":\"prod-city-1\",\"newStock\":99,\"reason\":\"Tamper\"}"))
                .andReturn();
        assertThat(crossRes.getResponse().getStatus()).isIn(403, 404);
    }

    @Test
    void refreshTokenRotationPreventsReplayAttack() throws Exception {
        JsonNode auth = login("rajesh@abcsupermarket.in", "password123");
        String initialRefresh = auth.get("refreshToken").asText();

        // First rotation succeeds
        MvcResult rotatedRes = mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + initialRefresh + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode rotatedJson = objectMapper.readTree(rotatedRes.getResponse().getContentAsString());
        String secondRefresh = rotatedJson.get("refreshToken").asText();
        assertThat(secondRefresh).isNotEqualTo(initialRefresh);

        // Replaying initialRefresh fails AND revokes family
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + initialRefresh + "\"}"))
                .andExpect(status().isUnauthorized());

        // Subsequent use of secondRefresh from the compromised family is also rejected
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + secondRefresh + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void posCheckoutIsIdempotentByClientUuid() throws Exception {
        JsonNode auth = login("manoj@abcsupermarket.in", "password123");
        String token = auth.get("accessToken").asText();
        String clientUuid = UUID.randomUUID().toString();

        String checkoutBody = """
                {
                  "clientUuid": "%s",
                  "customerName": "Walk-in",
                  "items": [{"productId": "prod-abc-3", "quantity": 2}],
                  "payments": [{"method": "UPI", "amount": 700.00, "referenceNumber": "UTR-9911"}]
                }
                """.formatted(clientUuid);

        // First checkout deducts 2 units (30 -> 28)
        MvcResult first = mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkoutBody))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode firstJson = objectMapper.readTree(first.getResponse().getContentAsString());
        assertThat(firstJson.get("idempotentReplay").asBoolean()).isFalse();
        String invoiceNumber = firstJson.get("invoice").get("invoiceNumber").asText();

        // Retry with same clientUuid returns same invoice without second stock deduction
        MvcResult second = mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkoutBody))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode secondJson = objectMapper.readTree(second.getResponse().getContentAsString());
        assertThat(secondJson.get("idempotentReplay").asBoolean()).isTrue();
        assertThat(secondJson.get("invoice").get("invoiceNumber").asText()).isEqualTo(invoiceNumber);
    }
}
