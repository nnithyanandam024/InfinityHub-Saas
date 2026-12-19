package com.infinityhub.api.pos;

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
class PosAndInventoryExtensionsTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String login(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void inventoryCrudUpdateDeleteAndSettingsPersistenceWork() throws Exception {
        String ownerToken = login("rajesh@abcsupermarket.in");
        String staffToken = login("manoj@abcsupermarket.in");

        // Create -> Update -> Delete Category
        MvcResult catRes = mockMvc.perform(post("/api/v1/inventory/categories")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Temp Snacks\",\"description\":\"Biscuits\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String catId = objectMapper.readTree(catRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/v1/inventory/categories/" + catId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Snacks & Bakery\",\"description\":\"Updated\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Snacks & Bakery"));

        mockMvc.perform(delete("/api/v1/inventory/categories/" + catId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // Create -> Update -> Delete Supplier
        MvcResult supRes = mockMvc.perform(post("/api/v1/inventory/suppliers")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Suresh\",\"companyName\":\"Metro Supply\",\"phone\":\"9876543210\",\"email\":\"suresh@metro.in\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String supId = objectMapper.readTree(supRes.getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/v1/inventory/suppliers/" + supId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyName\":\"Metro Wholesale Ltd\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.companyName").value("Metro Wholesale Ltd"));

        mockMvc.perform(delete("/api/v1/inventory/suppliers/" + supId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk());

        // Settings update allowed for TENANT_OWNER, forbidden for STAFF
        mockMvc.perform(patch("/api/v1/inventory/settings")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"settings\":{\"taxRate\":12.0}}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(patch("/api/v1/inventory/settings")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"+91 98401 99999\",\"settings\":{\"taxRate\":5.0,\"upiId\":\"abcsuper@upi\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.phone").value("+91 98401 99999"));
    }

    @Test
    void posShiftDrawerCustomersAndSalesReturnLifecycleWorks() throws Exception {
        String ownerToken = login("arvind@cityretailtools.com");
        String cashierToken = login("cashier@cityretailtools.com");

        // Init includes customers and taxConfig
        mockMvc.perform(get("/api/v1/pos/init")
                        .header("Authorization", "Bearer " + cashierToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customers").isArray())
                .andExpect(jsonPath("$.taxConfig.tradeName").value("City Retail Hardware"));

        // Cashier opens shift & records cash-in movement
        MvcResult shiftRes = mockMvc.perform(post("/api/v1/pos/shifts/open")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"registerId\":\"REG-01\",\"startingFloat\":2000}"))
                .andExpect(status().isCreated())
                .andReturn();
        String shiftId = objectMapper.readTree(shiftRes.getResponse().getContentAsString())
                .get("shift").get("id").asText();

        mockMvc.perform(post("/api/v1/pos/shifts/movement")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shiftId\":\"" + shiftId + "\",\"type\":\"cash_in\",\"amount\":500,\"reason\":\"Change float\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shift.cashIn").value(500))
                .andExpect(jsonPath("$.shift.expectedCashInDrawer").value(2500));

        // Create Khata customer + checkout + record repayment
        MvcResult custRes = mockMvc.perform(post("/api/v1/pos/customers")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ravi Builders\",\"phone\":\"9900112233\",\"creditLimit\":20000}"))
                .andExpect(status().isCreated())
                .andReturn();
        String custId = objectMapper.readTree(custRes.getResponse().getContentAsString()).get("id").asText();

        String clientUuid = UUID.randomUUID().toString();
        MvcResult checkoutRes = mockMvc.perform(post("/api/v1/pos/checkout")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "clientUuid": "%s",
                                  "customerId": "%s",
                                  "customerName": "Ravi Builders",
                                  "items": [{"productId": "prod-city-1", "quantity": 1}],
                                  "payments": [{"method": "CUSTOMER_CREDIT", "amount": 5000}]
                                }
                                """.formatted(clientUuid, custId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invoice.items[0].productId").value("prod-city-1"))
                .andReturn();
        String invoiceId = objectMapper.readTree(checkoutRes.getResponse().getContentAsString())
                .get("invoice").get("id").asText();

        mockMvc.perform(post("/api/v1/pos/customers/" + custId + "/payment")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":1000,\"paymentMethod\":\"cash\",\"reference\":\"RCPT-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customer.currentBalance").value(4000));

        // Return blocked for STAFF, allowed for OWNER
        mockMvc.perform(post("/api/v1/pos/invoices/" + invoiceId + "/return")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"returnedItems\":[{\"productId\":\"prod-city-1\",\"quantity\":1,\"refundAmount\":3499,\"reason\":\"Damaged\"}],\"refundMethod\":\"cash\"}"))
                .andExpect(status().isForbidden());

        MvcResult retRes = mockMvc.perform(post("/api/v1/pos/invoices/" + invoiceId + "/return")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"returnedItems\":[{\"productId\":\"prod-city-1\",\"quantity\":1,\"refundAmount\":3499,\"reason\":\"Damaged\"}],\"refundMethod\":\"cash\"}"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(retRes.getResponse().getContentAsString()).contains("creditNoteNumber");

        // Close shift cleanly
        mockMvc.perform(post("/api/v1/pos/shifts/close")
                        .header("Authorization", "Bearer " + cashierToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"shiftId\":\"" + shiftId + "\",\"actualCashCounted\":2500,\"closedBy\":\"Dinesh\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shift.status").value("closed"));
    }
}
