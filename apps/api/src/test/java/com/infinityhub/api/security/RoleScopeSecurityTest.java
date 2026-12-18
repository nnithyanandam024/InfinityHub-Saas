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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RoleScopeSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private String loginToken(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }

    @Test
    void superAdminIsBlockedFromTenantBusinessData() throws Exception {
        String superToken = loginToken("admin@infinityhub.io");

        // Allowed on platform admin routes
        mockMvc.perform(get("/api/v1/admin/tenants")
                        .header("Authorization", "Bearer " + superToken))
                .andExpect(status().isOk());

        // Strictly forbidden from tenant store data
        mockMvc.perform(get("/api/v1/inventory/products")
                        .header("Authorization", "Bearer " + superToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/pos/invoices")
                        .header("Authorization", "Bearer " + superToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void tenantUsersAreBlockedFromPlatformAdminConsole() throws Exception {
        String ownerToken = loginToken("rajesh@abcsupermarket.in");

        mockMvc.perform(get("/api/v1/admin/tenants")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void staffCannotMutateProductsAdjustStockOrManageTeam() throws Exception {
        String staffToken = loginToken("manoj@abcsupermarket.in");

        // Staff CAN view products & POS
        mockMvc.perform(get("/api/v1/inventory/products")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isOk());

        // Staff CANNOT adjust stock
        mockMvc.perform(post("/api/v1/inventory/stock/adjust")
                        .header("Authorization", "Bearer " + staffToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"productId\":\"prod-abc-1\",\"newStock\":50,\"reason\":\"Unauthorized\"}"))
                .andExpect(status().isForbidden());

        // Staff CANNOT view valuation profit metrics or manage team
        mockMvc.perform(get("/api/v1/inventory/reports/valuation")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/team")
                        .header("Authorization", "Bearer " + staffToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void suspendingTenantBlocksAccessImmediately() throws Exception {
        String superToken = loginToken("admin@infinityhub.io");
        String xyzToken = loginToken("rahul@xyzbistro.com");

        // Suspend tenant-xyz-restaurant
        mockMvc.perform(patch("/api/v1/admin/tenants/tenant-xyz-restaurant/status")
                        .header("Authorization", "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"suspended\"}"))
                .andExpect(status().isOk());

        // Existing token is rejected with 423 Locked
        mockMvc.perform(get("/api/v1/inventory/products")
                        .header("Authorization", "Bearer " + xyzToken))
                .andExpect(status().isLocked());

        // Reactivate back so test state remains clean
        mockMvc.perform(patch("/api/v1/admin/tenants/tenant-xyz-restaurant/status")
                        .header("Authorization", "Bearer " + superToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"active\"}"))
                .andExpect(status().isOk());
    }
}
